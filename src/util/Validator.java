package util;

import exception.InvalidInputException;

/**
 * Central validation, string normalization, date arithmetic (without java.time),
 * and educational credential hashing utilities.
 */
public class Validator {

    private static final int IST_OFFSET_MINUTES = 330; // +05:30 IST

    private Validator() {
    }

    // --- String immutability & normalization ---

    /**
     * Returns a trimmed, single-spaced String without mutating the caller's reference.
     */
    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        String trimmed = input.trim();
        StringBuilder sb = new StringBuilder();
        boolean prevSpace = false;
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            if (c == ' ') {
                if (!prevSpace) {
                    sb.append(c);
                    prevSpace = true;
                }
            } else {
                sb.append(c);
                prevSpace = false;
            }
        }
        return sb.toString();
    }

    public static String requireNonEmpty(String value, String fieldName) {
        String clean = normalize(value);
        if (clean.isEmpty()) {
            throw new InvalidInputException(fieldName + " cannot be empty.");
        }
        validateCsvSafe(clean, fieldName);
        return clean;
    }

    /**
     * Rejects characters that StreamTokenizer-based CSV cannot safely round-trip.
     */
    public static void validateCsvSafe(String value, String fieldName) {
        if (value == null) {
            return;
        }
        if (value.indexOf('"') >= 0 || value.indexOf('\\') >= 0
                || value.indexOf('\t') >= 0 || value.indexOf('\n') >= 0
                || value.indexOf('\r') >= 0) {
            throw new InvalidInputException(
                    fieldName + " cannot contain quotes, backslashes, tabs, or newlines.");
        }
    }

    public static String validateEmail(String email) {
        String clean = requireNonEmpty(email, "Email").toLowerCase();
        int at = clean.indexOf('@');
        int dot = clean.lastIndexOf('.');
        if (at <= 0 || dot <= at + 1 || dot >= clean.length() - 1 || clean.contains(" ")) {
            throw new InvalidInputException("Invalid email format: " + email);
        }
        return clean;
    }

    public static String validatePhone(String phone) {
        String clean = requireNonEmpty(phone, "Phone");
        if (clean.length() != 10) {
            throw new InvalidInputException("Phone must be exactly 10 digits.");
        }
        for (int i = 0; i < clean.length(); i++) {
            if (!Character.isDigit(clean.charAt(i))) {
                throw new InvalidInputException("Phone must contain digits only.");
            }
        }
        return clean;
    }

    public static int validateAge(int age) {
        if (age < 1 || age > 120) {
            throw new InvalidInputException("Age must be between 1 and 120.");
        }
        return age;
    }

    public static String validateGender(String gender) {
        String g = requireNonEmpty(gender, "Gender").toUpperCase();
        if (!g.equals("M") && !g.equals("F") && !g.equals("O")) {
            throw new InvalidInputException("Gender must be M, F, or O.");
        }
        return g;
    }

    public static String validateBerthPreference(String pref) {
        if (pref == null || pref.trim().isEmpty()) {
            return "NONE";
        }
        String p = pref.trim().toUpperCase();
        if (p.equals("LB") || p.equals("MB") || p.equals("UB")
                || p.equals("SL") || p.equals("SU") || p.equals("NONE")) {
            return p;
        }
        throw new InvalidInputException("Berth preference must be LB, MB, UB, SL, SU, or NONE.");
    }

    // --- Wrapper parsing with method overloading & multi-catch ---

    public static int parseIntSafe(String raw) {
        return parseIntSafe(raw, -1);
    }

    public static int parseIntSafe(String raw, int defaultValue) {
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException | NullPointerException e) {
            return defaultValue;
        }
    }

    public static double parseDoubleSafe(String raw, double defaultValue) {
        try {
            return Double.parseDouble(raw.trim());
        } catch (NumberFormatException | NullPointerException e) {
            return defaultValue;
        }
    }

    // --- Date arithmetic (yyyyMMdd, no java.time) ---

    public static boolean isLeapYear(int year) {
        return (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0);
    }

    public static int daysInMonth(int year, int month) {
        switch (month) {
            case 1: case 3: case 5: case 7: case 8: case 10: case 12:
                return 31;
            case 4: case 6: case 9: case 11:
                return 30;
            case 2:
                return isLeapYear(year) ? 29 : 28;
            default:
                return 0;
        }
    }

    public static boolean isValidDate(String yyyymmdd) {
        if (yyyymmdd == null || yyyymmdd.length() != 8) {
            return false;
        }
        for (int i = 0; i < 8; i++) {
            if (!Character.isDigit(yyyymmdd.charAt(i))) {
                return false;
            }
        }
        int year = Integer.parseInt(yyyymmdd.substring(0, 4));
        int month = Integer.parseInt(yyyymmdd.substring(4, 6));
        int day = Integer.parseInt(yyyymmdd.substring(6, 8));
        if (year < 1970 || year > 2100) {
            return false;
        }
        if (month < 1 || month > 12) {
            return false;
        }
        int maxDay = daysInMonth(year, month);
        return day >= 1 && day <= maxDay;
    }

    public static String requireValidDate(String yyyymmdd, String fieldName) {
        if (!isValidDate(yyyymmdd)) {
            throw new InvalidInputException(fieldName + " must be a valid yyyyMMdd date: " + yyyymmdd);
        }
        return yyyymmdd;
    }

    /**
     * Converts a valid yyyyMMdd string to days since 1970-01-01 (day 0).
     */
    public static long toDayNumber(String yyyymmdd) {
        requireValidDate(yyyymmdd, "Date");
        int year = Integer.parseInt(yyyymmdd.substring(0, 4));
        int month = Integer.parseInt(yyyymmdd.substring(4, 6));
        int day = Integer.parseInt(yyyymmdd.substring(6, 8));

        long days = 0;
        for (int y = 1970; y < year; y++) {
            days += isLeapYear(y) ? 366 : 365;
        }
        for (int m = 1; m < month; m++) {
            days += daysInMonth(year, m);
        }
        days += (day - 1);
        return days;
    }

    /**
     * Exact calendar difference (dateB - dateA) in days.
     */
    public static long daysBetween(String dateA, String dateB) {
        return toDayNumber(dateB) - toDayNumber(dateA);
    }

    public static String addDays(String yyyymmdd, int days) {
        return formatDayNumber(toDayNumber(yyyymmdd) + days);
    }

    public static String today() {
        return todayFromMillis(System.currentTimeMillis());
    }

    public static String todayFromMillis(long epochMillis) {
        long istMinutes = (epochMillis / 60000L) + IST_OFFSET_MINUTES;
        long totalDays = istMinutes / 1440L;
        if (istMinutes < 0 && istMinutes % 1440L != 0) {
            totalDays--;
        }
        return formatDayNumber(totalDays);
    }

    private static String formatDayNumber(long totalDays) {
        int year = 1970;
        while (true) {
            int yearDays = isLeapYear(year) ? 366 : 365;
            if (totalDays >= yearDays) {
                totalDays -= yearDays;
                year++;
            } else {
                break;
            }
        }
        int month = 1;
        while (month <= 12) {
            int mDays = daysInMonth(year, month);
            if (totalDays >= mDays) {
                totalDays -= mDays;
                month++;
            } else {
                break;
            }
        }
        int day = (int) totalDays + 1;
        return String.format("%04d%02d%02d", year, month, day);
    }

    public static int minuteOfDay() {
        return minuteOfDayFromMillis(System.currentTimeMillis());
    }

    public static int minuteOfDayFromMillis(long epochMillis) {
        long istMinutes = (epochMillis / 60000L) + IST_OFFSET_MINUTES;
        int mod = (int) (istMinutes % 1440L);
        return mod < 0 ? mod + 1440 : mod;
    }

    public static int parseTimeToMinutes(String hhmm) {
        if (hhmm == null || hhmm.length() != 5 || hhmm.charAt(2) != ':') {
            throw new InvalidInputException("Time must be in HH:mm format: " + hhmm);
        }
        int h = parseIntSafe(hhmm.substring(0, 2), -1);
        int m = parseIntSafe(hhmm.substring(3, 5), -1);
        if (h < 0 || h > 23 || m < 0 || m > 59) {
            throw new InvalidInputException("Invalid HH:mm time: " + hhmm);
        }
        return h * 60 + m;
    }

    public static String addMinutesToTime(String hhmm, int addMinutes) {
        int total = parseTimeToMinutes(hhmm) + addMinutes;
        int mod = ((total % 1440) + 1440) % 1440;
        return String.format("%02d:%02d", mod / 60, mod % 60);
    }

    public static int extractMonth(String yyyymmdd) {
        requireValidDate(yyyymmdd, "Date");
        return Integer.parseInt(yyyymmdd.substring(4, 6));
    }

    // --- Educational-only credential handling (NOT cryptographically secure) ---

    public static String generateSalt() {
        return Long.toHexString(System.nanoTime());
    }

    /**
     * Educational salted polynomial mixing digest. NOT suitable for production.
     */
    public static String makeCredential(String password, String salt) {
        if (password == null || password.isEmpty()) {
            throw new InvalidInputException("Password cannot be empty.");
        }
        validateCsvSafe(password, "Password");
        String combined = salt + ":" + password;
        long h1 = 1469598103934665603L;
        long h2 = 0x9e3779b97f4a7c15L;
        for (int round = 0; round < 1000; round++) {
            for (int i = 0; i < combined.length(); i++) {
                char c = combined.charAt(i);
                h1 = (h1 * 31L) ^ (c + round * 17L);
                h2 = (h2 * 131L) + (c ^ (h1 >>> 13));
            }
            h1 ^= (h2 >>> 7);
        }
        return salt + "$" + Long.toHexString(h1) + Long.toHexString(h2);
    }

    public static boolean verifyCredential(String rawPassword, String storedCredential) {
        if (rawPassword == null || storedCredential == null) {
            return false;
        }
        int sep = storedCredential.indexOf('$');
        if (sep <= 0) {
            return false;
        }
        String salt = storedCredential.substring(0, sep);
        String recomputed = makeCredential(rawPassword, salt);
        return storedCredential.equals(recomputed);
    }
}
