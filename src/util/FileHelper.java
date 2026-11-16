package util;

import exception.RailGuardException;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.StreamTokenizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Character-stream CSV/TXT persistence using FileReader, FileWriter, and StreamTokenizer.
 * Implements header verification, safe write (temp -> verify -> .old -> swap -> rollback),
 * interrupted-write recovery, and synchronized audit logging.
 */
public class FileHelper {

    public static final String HEADER_MAGIC = "RG1";
    private static final Object AUDIT_LOCK = new Object();

    private FileHelper() {
    }

    public static String toCsvLine(String[] fields) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            String val = fields[i] == null ? "" : fields[i];
            boolean needsQuote = val.indexOf(',') >= 0
                    || (val.length() > 0 && (val.charAt(0) == ' ' || val.charAt(val.length() - 1) == ' '));
            if (needsQuote) {
                sb.append('"').append(val).append('"');
            } else {
                sb.append(val);
            }
        }
        return sb.toString();
    }

    /**
     * Reads and parses all CSV records using StreamTokenizer.
     * Validates the RG1 header and field count; invalid rows are quarantined into quarantinedRows.
     */
    public static List<String[]> readRecords(
            File file,
            String expectedName,
            int expectedFields,
            List<String> quarantinedRows) throws RailGuardException {

        List<String[]> result = new ArrayList<>();
        if (!file.exists() || file.length() == 0) {
            return result;
        }

        List<String[]> rawRows = parseRawCsv(file, quarantinedRows);
        if (rawRows.isEmpty()) {
            return result;
        }

        String[] header = rawRows.get(0);
        if (header.length != 3
                || !HEADER_MAGIC.equals(header[0])
                || !expectedName.equals(header[1])
                || Validator.parseIntSafe(header[2], -1) != expectedFields) {
            throw new RailGuardException("BAD_HEADER",
                    "Invalid CSV header in " + file.getName() + ": " + Arrays.toString(header));
        }

        for (int i = 1; i < rawRows.size(); i++) {
            String[] row = rawRows.get(i);
            if (row.length != expectedFields) {
                if (quarantinedRows != null) {
                    quarantinedRows.add(file.getName() + " row#" + (i + 1)
                            + " wrong field count (" + row.length + " != " + expectedFields
                            + "): " + toCsvLine(row));
                }
            } else {
                result.add(row);
            }
        }
        return result;
    }

    /**
     * Low-level StreamTokenizer CSV parser.
     */
    public static List<String[]> parseRawCsv(File file, List<String> quarantinedRows)
            throws RailGuardException {
        List<String[]> rows = new ArrayList<>();
        try (FileReader reader = new FileReader(file)) {
            StreamTokenizer st = new StreamTokenizer(reader);
            st.resetSyntax();
            st.wordChars(0x20, 0xFF);
            st.ordinaryChar(',');
            st.quoteChar('"');
            st.whitespaceChars('\n', '\n');
            st.whitespaceChars('\r', '\r');
            st.eolIsSignificant(true);

            List<String> currentRow = new ArrayList<>();
            String currentField = "";
            boolean hasValue = false;
            boolean sawComma = false;
            boolean rowInvalid = false;
            int lineNo = 1;

            int tok;
            while ((tok = st.nextToken()) != StreamTokenizer.TT_EOF) {
                if (tok == StreamTokenizer.TT_EOL) {
                    if (rowInvalid) {
                        if (quarantinedRows != null) {
                            quarantinedRows.add(file.getName() + " line#" + lineNo + " syntax error");
                        }
                    } else if (!currentRow.isEmpty() || hasValue || sawComma) {
                        currentRow.add(currentField);
                        rows.add(currentRow.toArray(new String[0]));
                    }
                    currentRow.clear();
                    currentField = "";
                    hasValue = false;
                    sawComma = false;
                    rowInvalid = false;
                    lineNo++;
                } else if (rowInvalid) {
                    // Drain remaining tokens on this malformed line
                    continue;
                } else if (tok == ',') {
                    currentRow.add(currentField);
                    currentField = "";
                    hasValue = false;
                    sawComma = true;
                } else if (tok == StreamTokenizer.TT_WORD || tok == '"') {
                    if (hasValue) {
                        // Two values without a comma between them (e.g., ab"cd or "a""b")
                        rowInvalid = true;
                    } else {
                        currentField = st.sval == null ? "" : st.sval;
                        hasValue = true;
                    }
                } else {
                    // Unexpected ordinary character (e.g., tab or control char)
                    rowInvalid = true;
                }
            }

            if (rowInvalid) {
                if (quarantinedRows != null) {
                    quarantinedRows.add(file.getName() + " line#" + lineNo + " syntax error");
                }
            } else if (!currentRow.isEmpty() || hasValue || sawComma) {
                currentRow.add(currentField);
                rows.add(currentRow.toArray(new String[0]));
            }
        } catch (IOException e) {
            throw new RailGuardException("Failed to read CSV file: " + file.getName(), e);
        }
        return rows;
    }

    /**
     * Safe write: write .tmp -> verify round-trip -> rename original to .old ->
     * rename .tmp to target (rollback .old on failure) -> delete .old.
     */
    public static void writeRecordsSafely(
            File target,
            String fileLogicalName,
            int expectedFields,
            List<String[]> rows,
            File auditFile) throws RailGuardException {

        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }

        File tmpFile = new File(target.getPath() + ".tmp");
        File oldFile = new File(target.getPath() + ".old");

        try {
            // 1-2. Write .tmp
            try (FileWriter fw = new FileWriter(tmpFile)) {
                fw.write(HEADER_MAGIC + "," + fileLogicalName + "," + expectedFields + "\n");
                for (String[] row : rows) {
                    if (row.length != expectedFields) {
                        throw new RailGuardException("Row length mismatch before write: " + row.length);
                    }
                    fw.write(toCsvLine(row) + "\n");
                }
                fw.flush();
            }

            // 3. Re-parse and verify .tmp matches in-memory rows
            List<String> verifyErrors = new ArrayList<>();
            List<String[]> parsedBack = readRecords(tmpFile, fileLogicalName, expectedFields, verifyErrors);
            if (!verifyErrors.isEmpty() || parsedBack.size() != rows.size()) {
                appendAudit(auditFile, "WRITE_FAILED", target.getName() + " verification size/parse mismatch");
                throw new RailGuardException("Temp file verification failed for " + target.getName());
            }
            for (int i = 0; i < rows.size(); i++) {
                if (!Arrays.equals(rows.get(i), parsedBack.get(i))) {
                    appendAudit(auditFile, "WRITE_FAILED", target.getName() + " row mismatch at " + i);
                    throw new RailGuardException("Temp file content mismatch for " + target.getName());
                }
            }

            // 4. Rename existing target -> .old
            boolean hadOriginal = target.exists();
            if (hadOriginal) {
                if (oldFile.exists()) {
                    oldFile.delete();
                }
                if (!target.renameTo(oldFile)) {
                    appendAudit(auditFile, "WRITE_FAILED", target.getName() + " could not rename to .old");
                    throw new RailGuardException("Could not move original file to .old: " + target.getName());
                }
            }

            // 5. Rename .tmp -> target (rollback .old if this fails)
            if (!tmpFile.renameTo(target)) {
                if (hadOriginal && oldFile.exists()) {
                    oldFile.renameTo(target);
                }
                appendAudit(auditFile, "WRITE_ROLLBACK", target.getName() + " rename failed, restored .old");
                throw new RailGuardException("Could not commit temp file for " + target.getName());
            }

            // 6. Clean up .old
            if (oldFile.exists()) {
                oldFile.delete();
            }
            appendAudit(auditFile, "WRITE_OK", target.getName() + " rows=" + rows.size());
        } catch (IOException e) {
            appendAudit(auditFile, "WRITE_FAILED", target.getName() + " IO: " + e.getMessage());
            throw new RailGuardException("I/O error writing " + target.getName(), e);
        } finally {
            if (tmpFile.exists()) {
                tmpFile.delete();
            }
        }
    }

    /**
     * Startup recovery for crash windows between .old and .tmp renames.
     */
    public static List<String> recoverInterruptedWrites(File dataDir, File auditFile) {
        List<String> actions = new ArrayList<>();
        if (dataDir == null || !dataDir.exists()) {
            return actions;
        }
        File[] files = dataDir.listFiles();
        if (files == null) {
            return actions;
        }
        for (File f : files) {
            String name = f.getName();
            if (name.endsWith(".old")) {
                String baseName = name.substring(0, name.length() - 4);
                File target = new File(dataDir, baseName);
                File tmp = new File(dataDir, baseName + ".tmp");
                if (!target.exists()) {
                    if (tmp.exists() && isQuickHeaderValid(tmp)) {
                        tmp.renameTo(target);
                        f.delete();
                        String msg = "Promoted valid .tmp for missing " + baseName;
                        actions.add(msg);
                        appendAudit(auditFile, "RECOVER_TMP", msg);
                    } else {
                        f.renameTo(target);
                        if (tmp.exists()) tmp.delete();
                        String msg = "Restored .old for missing " + baseName;
                        actions.add(msg);
                        appendAudit(auditFile, "RECOVER_OLD", msg);
                    }
                } else {
                    f.delete();
                    actions.add("Removed stray " + name);
                }
            } else if (name.endsWith(".tmp")) {
                String baseName = name.substring(0, name.length() - 4);
                File target = new File(dataDir, baseName);
                if (!target.exists() && isQuickHeaderValid(f)) {
                    f.renameTo(target);
                    String msg = "Promoted orphan valid .tmp for " + baseName;
                    actions.add(msg);
                    appendAudit(auditFile, "RECOVER_TMP", msg);
                } else {
                    f.delete();
                    actions.add("Removed stray " + name);
                }
            }
        }
        return actions;
    }

    private static boolean isQuickHeaderValid(File file) {
        if (!file.exists() || file.length() == 0) {
            return false;
        }
        try {
            List<String> errs = new ArrayList<>();
            List<String[]> rows = parseRawCsv(file, errs);
            if (!errs.isEmpty() || rows.isEmpty()) {
                return false;
            }
            String[] header = rows.get(0);
            if (header.length != 3 || !HEADER_MAGIC.equals(header[0])) {
                return false;
            }
            int expectedFields = Validator.parseIntSafe(header[2], -1);
            if (expectedFields <= 0) {
                return false;
            }
            for (int i = 1; i < rows.size(); i++) {
                if (rows.get(i).length != expectedFields) {
                    return false;
                }
            }
            return true;
        } catch (RailGuardException e) {
            return false;
        }
    }

    public static void appendAudit(File auditFile, String event, String details) {
        if (auditFile == null) {
            return;
        }
        synchronized (AUDIT_LOCK) {
            File parent = auditFile.getParentFile();
            if (parent != null && !parent.exists()) {
                parent.mkdirs();
            }
            String safeDetails = details == null ? "" : details.replace('\n', ' ').replace('\r', ' ');
            String line = System.currentTimeMillis() + "|" + event + "|" + safeDetails + "\n";
            try (FileWriter fw = new FileWriter(auditFile, true)) {
                fw.write(line);
                fw.flush();
            } catch (IOException ignored) {
                // Avoid cascading crashes if audit log cannot be written
            }
        }
    }
}
