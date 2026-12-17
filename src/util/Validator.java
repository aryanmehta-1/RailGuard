package util;

import exception.RailGuardException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;

/**
 * Input validation (email, phone, age, gender, berth) and date/time helper methods.
 */
public class Validator {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    private Validator() {}

    public static String requireNonEmpty(String value, String field) throws RailGuardException {
        if (value == null || value.trim().isEmpty()) {
            throw new RailGuardException(field + " cannot be empty.");
        }
        return value.trim().replaceAll(" +", " ");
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
            LocalDate.parse(yyyymmdd, DATE_FMT);
            return yyyymmdd;
        } catch (Exception e) {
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

    public static String today() { return LocalDate.now().format(DATE_FMT); }

    public static int minuteOfDay() {
        LocalTime now = LocalTime.now();
        return now.getHour() * 60 + now.getMinute();
    }

    public static int parseTimeToMinutes(String hhmm) throws RailGuardException {
        try {
            LocalTime t = LocalTime.parse(hhmm, TIME_FMT);
            return t.getHour() * 60 + t.getMinute();
        } catch (DateTimeParseException | NullPointerException e) {
            throw new RailGuardException("Time must be in HH:mm format: " + hhmm);
        }
    }

    public static int extractMonth(String yyyymmdd) throws RailGuardException {
        requireValidDate(yyyymmdd, "Date");
        return Integer.parseInt(yyyymmdd.substring(4, 6));
    }

    public static long extractNumber(String id) {
        if (id == null) return 0;
        String digits = id.replaceAll("[^0-9]", "");
        return digits.isEmpty() ? 0 : Long.parseLong(digits);
    }
}