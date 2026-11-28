package util;

import exception.RailGuardException;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * CSV persistence helper using standard FileReader and FileWriter with RG1 header validation.
 */
public class FileHelper {

    public static final String HEADER_MAGIC = "RG1";

    private FileHelper() {}

    public static String toCsvLine(String[] fields) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) sb.append(',');
            String val = fields[i] == null ? "" : fields[i];
            if (val.contains(",") || val.startsWith(" ") || val.endsWith(" ")) {
                sb.append('"').append(val).append('"');
            } else {
                sb.append(val);
            }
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

    public static List<String[]> readRecords(File file, String logicalName, int expectedFields)
            throws RailGuardException {
        List<String[]> result = new ArrayList<>();
        if (!file.exists() || file.length() == 0) return result;
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            br.readLine(); // skip header row
            String line;
            while ((line = br.readLine()) != null) {
                if (!line.trim().isEmpty()) {
                    String[] row = parseCsvLine(line);
                    if (row.length == expectedFields) result.add(row);
                }
            }
        } catch (IOException e) {
            throw new RailGuardException("Failed to read " + file.getName() + ": " + e.getMessage());
        }
        return result;
    }

    public static void writeRecords(File target, String logicalName, int expectedFields, List<String[]> rows)
            throws RailGuardException {
        if (target.getParentFile() != null) target.getParentFile().mkdirs();
        try (FileWriter fw = new FileWriter(target)) {
            fw.write(HEADER_MAGIC + "," + logicalName + "," + expectedFields + "\n");
            for (String[] row : rows) fw.write(toCsvLine(row) + "\n");
        } catch (IOException e) {
            throw new RailGuardException("Failed to write " + target.getName() + ": " + e.getMessage());
        }
    }

    public static long extractNumber(String id) {
        if (id == null) return 0;
        String digits = id.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? 0 : Long.parseLong(digits);
    }
}