package model;

import exception.InvalidInputException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import util.Validator;

/**
 * Train schedule and travel-class configuration.
 * Implements Comparable<Train> for natural sorting by departure time, then train number.
 */
public class Train implements Comparable<Train> {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_CANCELLED = "CANCELLED";

    private final String trainNo;
    private String name;
    private String routeId;
    private String departureTime; // HH:mm
    private String arrivalTime;   // HH:mm
    private String status;
    private final LinkedHashMap<String, String> classConfigs;

    public Train(
            String trainNo,
            String name,
            String routeId,
            String departureTime,
            String arrivalTime,
            String status,
            LinkedHashMap<String, String> classConfigs) {
        this.trainNo = Validator.requireNonEmpty(trainNo, "Train No").toUpperCase();
        this.name = Validator.requireNonEmpty(name, "Train Name");
        this.routeId = Validator.requireNonEmpty(routeId, "Route ID").toUpperCase();
        Validator.parseTimeToMinutes(departureTime);
        Validator.parseTimeToMinutes(arrivalTime);
        this.departureTime = departureTime;
        this.arrivalTime = arrivalTime;
        String st = Validator.requireNonEmpty(status, "Train Status").toUpperCase();
        if (!STATUS_ACTIVE.equals(st) && !STATUS_CANCELLED.equals(st)) {
            throw new InvalidInputException("Train status must be ACTIVE or CANCELLED.");
        }
        this.status = st;
        if (classConfigs == null || classConfigs.isEmpty()) {
            throw new InvalidInputException("Train must define at least one travel class.");
        }
        this.classConfigs = new LinkedHashMap<>();
        for (Map.Entry<String, String> e : classConfigs.entrySet()) {
            String cls = Validator.requireNonEmpty(e.getKey(), "Travel Class").toUpperCase();
            parseSpec(e.getValue());
            this.classConfigs.put(cls, e.getValue().trim());
        }
    }

    private static String[] parseSpec(String spec) {
        int xIdx = spec.indexOf('x');
        int atIdx = spec.indexOf('@');
        int rIdx = spec.indexOf("/R");
        int wIdx = spec.indexOf("/W");
        if (xIdx <= 0 || atIdx <= xIdx + 1 || rIdx <= atIdx + 1 || wIdx <= rIdx + 2) {
            throw new InvalidInputException("Invalid class spec: " + spec);
        }
        String coaches = spec.substring(0, xIdx);
        String seats = spec.substring(xIdx + 1, atIdx);
        String rate = spec.substring(atIdx + 1, rIdx);
        String rac = spec.substring(rIdx + 2, wIdx);
        String wl = spec.substring(wIdx + 2);
        int c = Integer.parseInt(coaches);
        int s = Integer.parseInt(seats);
        double rt = Double.parseDouble(rate);
        int rc = Integer.parseInt(rac);
        int wc = Integer.parseInt(wl);
        if (c <= 0 || s <= 0 || rt <= 0 || rc < 0 || wc < 0) {
            throw new InvalidInputException("Non-positive values in class spec: " + spec);
        }
        return new String[] { coaches, seats, rate, rac, wl };
    }

    public boolean hasClass(String travelClass) {
        return travelClass != null && classConfigs.containsKey(travelClass.trim().toUpperCase());
    }

    private String[] requireSpec(String travelClass) {
        String key = Validator.requireNonEmpty(travelClass, "Travel Class").toUpperCase();
        String spec = classConfigs.get(key);
        if (spec == null) {
            throw new InvalidInputException("Class " + key + " not available on train " + trainNo);
        }
        return parseSpec(spec);
    }

    public int getCoaches(String travelClass) { return Integer.parseInt(requireSpec(travelClass)[0]); }
    public int getSeatsPerCoach(String travelClass) { return Integer.parseInt(requireSpec(travelClass)[1]); }
    public double getRatePerKm(String travelClass) { return Double.parseDouble(requireSpec(travelClass)[2]); }
    public int getRacCapacity(String travelClass) { return Integer.parseInt(requireSpec(travelClass)[3]); }
    public int getWlCapacity(String travelClass) { return Integer.parseInt(requireSpec(travelClass)[4]); }

    public String getTrainNo() { return trainNo; }
    public String getName() { return name; }
    public String getRouteId() { return routeId; }
    public String getDepartureTime() { return departureTime; }
    public String getArrivalTime() { return arrivalTime; }
    public String getStatus() { return status; }
    public Map<String, String> getClassConfigs() { return Collections.unmodifiableMap(classConfigs); }

    public void setName(String name) { this.name = Validator.requireNonEmpty(name, "Train Name"); }
    public void setRouteId(String routeId) { this.routeId = Validator.requireNonEmpty(routeId, "Route ID").toUpperCase(); }
    public void setDepartureTime(String dep) { Validator.parseTimeToMinutes(dep); this.departureTime = dep; }
    public void setArrivalTime(String arr) { Validator.parseTimeToMinutes(arr); this.arrivalTime = arr; }
    public void setStatus(String status) { this.status = Validator.requireNonEmpty(status, "Status").toUpperCase(); }

    public void setClassConfig(String travelClass, String spec) {
        parseSpec(spec);
        this.classConfigs.put(Validator.requireNonEmpty(travelClass, "Class").toUpperCase(), spec.trim());
    }

    public double getLowestRatePerKm() {
        double min = Double.MAX_VALUE;
        for (String cls : classConfigs.keySet()) {
            double r = getRatePerKm(cls);
            if (r < min) min = r;
        }
        return min == Double.MAX_VALUE ? 0.0 : min;
    }

    @Override
    public int compareTo(Train other) {
        int cmp = this.departureTime.compareTo(other.departureTime);
        if (cmp != 0) return cmp;
        return this.trainNo.compareTo(other.trainNo);
    }

    public String[] toCsvRow() {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, String> e : classConfigs.entrySet()) {
            if (!first) sb.append('|');
            sb.append(e.getKey()).append('=').append(e.getValue());
            first = false;
        }
        return new String[] { trainNo, name, routeId, departureTime, arrivalTime, status, sb.toString() };
    }

    public static Train fromCsvRow(String[] r) {
        if (r == null || r.length != 7) {
            throw new InvalidInputException("Invalid train row.");
        }
        LinkedHashMap<String, String> cfg = new LinkedHashMap<>();
        String[] entries = r[6].split("\\|");
        for (String entry : entries) {
            int eq = entry.indexOf('=');
            if (eq <= 0 || eq == entry.length() - 1) {
                throw new InvalidInputException("Malformed class config: " + entry);
            }
            cfg.put(entry.substring(0, eq).trim().toUpperCase(), entry.substring(eq + 1).trim());
        }
        return new Train(r[0], r[1], r[2], r[3], r[4], r[5], cfg);
    }
}
