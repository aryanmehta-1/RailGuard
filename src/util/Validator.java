package util;

import exception.RailGuardException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

/**
 * Input validation, IST date/time calculations, and salted password hashing.
 */
public class Validator {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private Validator() {}

    public static String requireNonEmpty(String value, String field) throws RailGuardException {
        if (value == null || value.trim().isEmpty()) {
            throw new RailGuardException(field + " cannot be empty.");
        }
        String clean = value.trim().replaceAll(" +", " ");
        if (clean.contains("\"") || clean.contains("\n") || clean.contains("\r")) {
            throw new RailGuardException(field + " contains invalid characters.");
        }
        return clean;
    }

    public static String validateEmail(String email) throws RailGuardException {
        String clean = requireNonEmpty(email, "Email").toLowerCase();
        int at = clean.indexOf('@'), dot = clean.lastIndexOf('.');
        if (at <= 0 || dot <= at + 1 || dot >= clean.length() - 1 || clean.contains(" ")) {
            throw new RailGuardException("Invalid email format: " + email);
        }
        return clean;
    }

    public static String validatePhone(String phone) throws RailGuardException {
        String clean = requireNonEmpty(phone, "Phone");
        if (!clean.matches("\\d{10}")) throw new RailGuardException("Phone must be exactly 10 digits.");
        return clean;
    }

    public static int validateAge(int age) throws RailGuardException {
        if (age < 1 || age > 120) throw new RailGuardException("Age must be between 1 and 120.");
        return age;
    }

    public static String validateGender(String gender) throws RailGuardException {
        String g = requireNonEmpty(gender, "Gender").toUpperCase();
        if (!g.equals("M") && !g.equals("F") && !g.equals("O")) {
            throw new RailGuardException("Gender must be M, F, or O.");
        }
        return g;
    }

    public static String validateBerthPreference(String pref) throws RailGuardException {
        if (pref == null || pref.trim().isEmpty()) return "NONE";
        String p = pref.trim().toUpperCase();
        if (p.equals("LB") || p.equals("MB") || p.equals("UB")
                || p.equals("SL") || p.equals("SU") || p.equals("NONE")) return p;
        throw new RailGuardException("Berth preference must be LB, MB, UB, SL, SU, or NONE.");
    }

    public static int parseIntSafe(String raw, int fallback) {
        try { return Integer.parseInt(raw.trim()); }
        catch (Exception e) { return fallback; }
    }

    public static String requireValidDate(String yyyymmdd, String field) throws RailGuardException {
        try {
            if (yyyymmdd == null || yyyymmdd.length() != 8) throw new RailGuardException("bad");
            int y = LocalDate.parse(yyyymmdd, DATE_FMT).getYear();
            if (y < 1970 || y > 2100) throw new RailGuardException("bad");
            return yyyymmdd;
        } catch (DateTimeParseException | RailGuardException e) {
            throw new RailGuardException(field + " must be a valid yyyyMMdd date: " + yyyymmdd);
        }
    }

    public static long daysBetween(String dateA, String dateB) throws RailGuardException {
        requireValidDate(dateA, "Date");
        requireValidDate(dateB, "Date");
        return ChronoUnit.DAYS.between(LocalDate.parse(dateA, DATE_FMT), LocalDate.parse(dateB, DATE_FMT));
    }

    public static String addDays(String yyyymmdd, int days) throws RailGuardException {
        requireValidDate(yyyymmdd, "Date");
        return LocalDate.parse(yyyymmdd, DATE_FMT).plusDays(days).format(DATE_FMT);
    }

    public static String today() { return LocalDate.now(IST).format(DATE_FMT); }

    public static int minuteOfDay() {
        LocalTime now = LocalTime.now(IST);
        return now.getHour() * 60 + now.getMinute();
    }

    public static int parseTimeToMinutes(String hhmm) throws RailGuardException {
        try {
            if (hhmm == null || hhmm.length() != 5) throw new RailGuardException("bad");
            LocalTime t = LocalTime.parse(hhmm, TIME_FMT);
            return t.getHour() * 60 + t.getMinute();
        } catch (DateTimeParseException | RailGuardException e) {
            throw new RailGuardException("Time must be in HH:mm format: " + hhmm);
        }
    }

    public static int extractMonth(String yyyymmdd) throws RailGuardException {
        requireValidDate(yyyymmdd, "Date");
        return Integer.parseInt(yyyymmdd.substring(4, 6));
    }

    public static String generateSalt() { return Long.toHexString(System.nanoTime()); }

    public static String makeCredential(String password, String salt) throws RailGuardException {
        if (password == null || password.isEmpty()) throw new RailGuardException("Password cannot be empty.");
        String combined = salt + ":" + password;
        long h1 = 1469598103934665603L, h2 = 0x9e3779b97f4a7c15L;
        for (int r = 0; r < 1000; r++) {
            for (int i = 0; i < combined.length(); i++) {
                char c = combined.charAt(i);
                h1 = (h1 * 31L) ^ (c + r * 17L);
                h2 = (h2 * 131L) + (c ^ (h1 >>> 13));
            }
            h1 ^= (h2 >>> 7);
        }
        return salt + "$" + Long.toHexString(h1) + Long.toHexString(h2);
    }

    public static boolean verifyCredential(String rawPassword, String storedCredential) throws RailGuardException {
        if (rawPassword == null || storedCredential == null) return false;
        int sep = storedCredential.indexOf('$');
        return sep > 0 && storedCredential.equals(makeCredential(rawPassword, storedCredential.substring(0, sep)));
    }
}