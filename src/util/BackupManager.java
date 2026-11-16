package util;

import exception.RailGuardException;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Byte-stream snapshot backup manager using FileInputStream/FileOutputStream
 * with checksums and atomic .partial -> final folder rename.
 */
public class BackupManager {

    private static final int MAX_SNAPSHOTS = 5;
    private static final String[] DATA_FILES = {
        "users.csv", "trains.csv", "routes.csv", "inventory.csv",
        "bookings.csv", "waitlist.csv", "refunds.csv", "delays.csv",
        "audit_log.txt"
    };

    private final File dataDir;
    private final File backupDir;
    private final File auditFile;

    public BackupManager(File dataDir, File backupDir, File auditFile) {
        this.dataDir = dataDir;
        this.backupDir = backupDir;
        this.auditFile = auditFile;
        if (!backupDir.exists()) {
            backupDir.mkdirs();
        }
    }

    public static long copyFile(File src, File dst) throws RailGuardException {
        long checksum = 0;
        byte[] buffer = new byte[4096];
        try (FileInputStream fis = new FileInputStream(src);
             FileOutputStream fos = new FileOutputStream(dst)) {
            int read;
            while ((read = fis.read(buffer)) != -1) {
                fos.write(buffer, 0, read);
                for (int i = 0; i < read; i++) {
                    checksum += (buffer[i] & 0xFF);
                }
            }
            fos.flush();
        } catch (IOException e) {
            throw new RailGuardException("Byte-stream copy failed for " + src.getName(), e);
        }
        return checksum;
    }

    public synchronized File createSnapshot(String reason) throws RailGuardException {
        if (!backupDir.exists()) {
            backupDir.mkdirs();
        }
        long stamp = System.currentTimeMillis();
        File partialDir = new File(backupDir, "snapshot_" + stamp + ".partial");
        File finalDir = new File(backupDir, "snapshot_" + stamp);
        while (partialDir.exists() || finalDir.exists()) {
            stamp++;
            partialDir = new File(backupDir, "snapshot_" + stamp + ".partial");
            finalDir = new File(backupDir, "snapshot_" + stamp);
        }

        if (!partialDir.mkdirs()) {
            throw new RailGuardException("Could not create snapshot directory: " + partialDir.getName());
        }

        StringBuilder manifest = new StringBuilder();
        manifest.append("RG1,manifest,3\n");
        for (String fileName : DATA_FILES) {
            File src = new File(dataDir, fileName);
            if (src.exists()) {
                File dst = new File(partialDir, fileName);
                long checksum = copyFile(src, dst);
                manifest.append(fileName).append(',').append(dst.length()).append(',').append(checksum).append('\n');
            }
        }

        File manifestFile = new File(partialDir, "MANIFEST.txt");
        try (FileWriter fw = new FileWriter(manifestFile)) {
            fw.write(manifest.toString());
            fw.flush();
        } catch (IOException e) {
            throw new RailGuardException("Failed to write snapshot MANIFEST.txt", e);
        }

        if (!partialDir.renameTo(finalDir)) {
            throw new RailGuardException("Failed to finalize snapshot folder: " + finalDir.getName());
        }

        FileHelper.appendAudit(auditFile, "BACKUP_OK", finalDir.getName() + " reason=" + reason);
        pruneOldSnapshots();
        return finalDir;
    }

    private void pruneOldSnapshots() {
        List<File> list = new ArrayList<>();
        File[] entries = backupDir.listFiles();
        if (entries == null) return;
        for (File f : entries) {
            if (f.isDirectory() && f.getName().startsWith("snapshot_") && !f.getName().endsWith(".partial")) {
                if (new File(f, "MANIFEST.txt").exists()) {
                    list.add(f);
                }
            }
        }
        list.sort(Comparator.comparing(File::getName).reversed());
        for (int i = MAX_SNAPSHOTS; i < list.size(); i++) {
            deleteDirectory(list.get(i));
        }
    }

    private void deleteDirectory(File dir) {
        File[] children = dir.listFiles();
        if (children != null) {
            for (File c : children) {
                if (c.isDirectory()) {
                    deleteDirectory(c);
                } else {
                    c.delete();
                }
            }
        }
        dir.delete();
    }
}
