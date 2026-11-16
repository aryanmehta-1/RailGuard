package dao;

import exception.RailGuardException;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import util.BackupManager;
import util.FileHelper;

/**
 * Generic CSV-backed Repository implementation using LinkedHashMap to preserve record order.
 */
public class FileRepository<T> implements Repository<T> {

    private final File file;
    private final String logicalName;
    private final int fieldCount;
    private final Function<T, String> idExtractor;
    private final Function<T, String[]> serializer;
    private final Function<String[], T> deserializer;
    private final File auditFile;
    private final BackupManager backupManager;

    private final Map<String, T> cache = new LinkedHashMap<>();
    private final List<String> lastQuarantined = new ArrayList<>();
    private boolean quarantinedBeforeSave = false;

    public FileRepository(
            File file,
            String logicalName,
            int fieldCount,
            Function<T, String> idExtractor,
            Function<T, String[]> serializer,
            Function<String[], T> deserializer,
            File auditFile,
            BackupManager backupManager) {
        this.file = file;
        this.logicalName = logicalName;
        this.fieldCount = fieldCount;
        this.idExtractor = idExtractor;
        this.serializer = serializer;
        this.deserializer = deserializer;
        this.auditFile = auditFile;
        this.backupManager = backupManager;
    }

    @Override
    public synchronized void reload() throws RailGuardException {
        cache.clear();
        lastQuarantined.clear();
        quarantinedBeforeSave = false;

        List<String[]> rows = FileHelper.readRecords(file, logicalName, fieldCount, lastQuarantined);
        for (int i = 0; i < rows.size(); i++) {
            String[] row = rows.get(i);
            try {
                T entity = deserializer.apply(row);
                String id = idExtractor.apply(entity);
                cache.put(id, entity);
            } catch (RuntimeException e) {
                lastQuarantined.add(file.getName() + " row#" + (i + 2)
                        + " semantic error (" + e.getMessage() + "): " + FileHelper.toCsvLine(row));
            }
        }
        if (!lastQuarantined.isEmpty()) {
            quarantinedBeforeSave = true;
            for (String q : lastQuarantined) {
                FileHelper.appendAudit(auditFile, "QUARANTINE", q);
            }
        }
    }

    @Override
    public synchronized List<T> findAll() {
        return new ArrayList<>(cache.values());
    }

    @Override
    public synchronized T findById(String id) {
        if (id == null) {
            return null;
        }
        return cache.get(id);
    }

    @Override
    public synchronized void save(T entity) throws RailGuardException {
        String id = idExtractor.apply(entity);
        cache.put(id, entity);
        saveAll();
    }

    @Override
    public synchronized boolean delete(String id) throws RailGuardException {
        if (cache.remove(id) != null) {
            saveAll();
            return true;
        }
        return false;
    }

    @Override
    public synchronized List<T> findWhere(Predicate<? super T> filter) {
        List<T> matches = new ArrayList<>();
        for (T item : cache.values()) {
            if (filter.test(item)) {
                matches.add(item);
            }
        }
        return matches;
    }

    @Override
    public synchronized void saveAll() throws RailGuardException {
        if (quarantinedBeforeSave && backupManager != null && file.exists()) {
            backupManager.createSnapshot("before_quarantine_save_" + logicalName);
            quarantinedBeforeSave = false;
        }
        List<String[]> rows = new ArrayList<>();
        for (T entity : cache.values()) {
            rows.add(serializer.apply(entity));
        }
        FileHelper.writeRecordsSafely(file, logicalName, fieldCount, rows, auditFile);
    }

    @Override
    public String getFileName() {
        return file.getName();
    }
}
