package util;

import exception.RailGuardException;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Handles CSV persistence, audit logging, ID extraction, and backup snapshots.
 */
public class FileHelper {

    public static final String HEADER_MAGIC = "RG1";
    private static final File AUDIT_FILE = new File("data/audit_log.txt");
    private static final String[] DATA_FILES = {
        "users.csv", "trains.csv", "routes.csv", "inventory.csv", "bookings.csv", "refunds.csv", "audit_log.txt"
    };

    private FileHelper() {}

    public static String toCsvLine(String[] fields) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) sb.append(',');
            String val = fields[i] == null ? "" : fields[i];
            if (val.contains(",") || val.startsWith(" ") || val.endsWith(" ")) sb.append('"').append(val).append('"');
            else sb.append(val);
        }
        return sb.toString();
    }

    public static String[] parseCsvLine(String line) {
        List<String> fields = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') inQuotes = !inQuotes;
            else if (c == ',' && !inQuotes) { fields.add(cur.toString()); cur.setLength(0); }
            else cur.append(c);
        }
        fields.add(cur.toString());
        return fields.toArray(new String[0]);
    }

    public static List<String[]> readRecords(File file, String logicalName, int expectedFields) throws RailGuardException {
        List<String[]> result = new ArrayList<>();
        if (!file.exists() || file.length() == 0) return result;
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String headerLine = br.readLine();
            if (headerLine == null) return result;
            String[] h = parseCsvLine(headerLine);
            if (h.length != 3 || !HEADER_MAGIC.equals(h[0]) || !logicalName.equals(h[1])
                    || Validator.parseIntSafe(h[2], -1) != expectedFields) {
                throw new RailGuardException("Invalid CSV header in " + file.getName());
            }
            String line;
            while ((line = br.readLine()) != null) {
                if (!line.trim().isEmpty()) {
                    String[] row = parseCsvLine(line);
                    if (row.length == expectedFields) result.add(row);
                }
            }
        } catch (IOException e) { throw new RailGuardException("Failed to read " + file.getName() + ": " + e.getMessage()); }
        return result;
    }

    public static void writeRecords(File target, String logicalName, int expectedFields, List<String[]> rows) throws RailGuardException {
        if (target.getParentFile() != null) target.getParentFile().mkdirs();
        File tmp = new File(target.getPath() + ".tmp");
        try (FileWriter fw = new FileWriter(tmp)) {
            fw.write(HEADER_MAGIC + "," + logicalName + "," + expectedFields + "\n");
            for (String[] row : rows) fw.write(toCsvLine(row) + "\n");
        } catch (IOException e) { throw new RailGuardException("Failed to write " + target.getName() + ": " + e.getMessage()); }
        if (target.exists()) target.delete();
        if (!tmp.renameTo(target)) throw new RailGuardException("Could not save " + target.getName());
    }

    public static void appendAudit(String event, String details) {
        if (AUDIT_FILE.getParentFile() != null) AUDIT_FILE.getParentFile().mkdirs();
        String safe = details == null ? "" : details.replace('\n', ' ').replace('\r', ' ');
        try (FileWriter fw = new FileWriter(AUDIT_FILE, true)) {
            fw.write(System.currentTimeMillis() + "|" + event + "|" + safe + "\n");
        } catch (IOException ignored) {}
    }

    public static long extractNumber(String id) {
        if (id == null) return 0;
        String digits = id.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? 0 : Long.parseLong(digits);
    }

    public static void createBackupSnapshot() throws RailGuardException {
        File backupRoot = new File("backup");
        File snapDir = new File(backupRoot, "snapshot_" + System.currentTimeMillis());
        snapDir.mkdirs();
        byte[] buf = new byte[4096];
        for (String name : DATA_FILES) {
            File src = new File("data", name);
            if (!src.exists()) continue;
            try (FileInputStream in = new FileInputStream(src); FileOutputStream out = new FileOutputStream(new File(snapDir, name))) {
                int len;
                while ((len = in.read(buf)) != -1) out.write(buf, 0, len);
            } catch (IOException e) { throw new RailGuardException("Backup failed for " + name); }
        }
        File[] all = backupRoot.listFiles();
        if (all == null) return;
        List<File> snaps = new ArrayList<>();
        for (File f : all) if (f.isDirectory() && f.getName().startsWith("snapshot_")) snaps.add(f);
        snaps.sort(Comparator.comparing(File::getName).reversed());
        for (int i = 5; i < snaps.size(); i++) deleteFolder(snaps.get(i));
    }

    private static void deleteFolder(File dir) {
        File[] children = dir.listFiles();
        if (children != null) for (File c : children) deleteFolder(c);
        dir.delete();
    }
}