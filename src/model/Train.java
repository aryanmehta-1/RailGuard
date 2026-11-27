package model;

import exception.RailGuardException;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import util.Validator;

/**
 * Train schedule and travel-class configuration (sorted by departure time).
 */
public class Train implements Comparable<Train> {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_CANCELLED = "CANCELLED";

    private final String trainNo;
    private String name;
    private final String routeId;
    private String departureTime;
    private String arrivalTime;
    private final String status;
    private final LinkedHashMap<String, String> classConfigs = new LinkedHashMap<>();

    public Train(String trainNo, String name, String routeId, String departureTime,
                 String arrivalTime, String status, LinkedHashMap<String, String> configs)
            throws RailGuardException {
        this.trainNo = Validator.requireNonEmpty(trainNo, "Train No").toUpperCase();
        this.name = Validator.requireNonEmpty(name, "Train Name");
        this.routeId = Validator.requireNonEmpty(routeId, "Route ID").toUpperCase();
        Validator.parseTimeToMinutes(departureTime);
        Validator.parseTimeToMinutes(arrivalTime);
        this.departureTime = departureTime;
        this.arrivalTime = arrivalTime;
        this.status = Validator.requireNonEmpty(status, "Status").toUpperCase();
        if (configs == null || configs.isEmpty()) throw new RailGuardException("Add at least one travel class.");
        for (Map.Entry<String, String> e : configs.entrySet()) {
            parseSpec(e.getValue().trim());
            this.classConfigs.put(Validator.requireNonEmpty(e.getKey(), "Class").toUpperCase(), e.getValue().trim());
        }
    }

    private static String[] parseSpec(String spec) throws RailGuardException {
        int x = spec.indexOf('x'), at = spec.indexOf('@'), r = spec.indexOf("/R"), w = spec.indexOf("/W");
        if (x <= 0 || at <= x + 1 || r <= at + 1 || w <= r + 2) {
            throw new RailGuardException("Invalid class spec: " + spec);
        }
        String[] parts = {
            spec.substring(0, x), spec.substring(x + 1, at),
            spec.substring(at + 1, r), spec.substring(r + 2, w), spec.substring(w + 2)
        };
        if (Integer.parseInt(parts[0]) <= 0 || Integer.parseInt(parts[1]) <= 0 || Double.parseDouble(parts[2]) <= 0) {
            throw new RailGuardException("Coach/seat/rate must be positive in: " + spec);
        }
        return parts;
    }

    private String[] requireSpec(String cls) throws RailGuardException {
        String spec = classConfigs.get(Validator.requireNonEmpty(cls, "Travel Class").toUpperCase());
        if (spec == null) throw new RailGuardException("Class " + cls + " not available on train " + trainNo);
        return parseSpec(spec);
    }

    public boolean hasClass(String cls) { return cls != null && classConfigs.containsKey(cls.trim().toUpperCase()); }
    public int getCoaches(String cls) throws RailGuardException { return Integer.parseInt(requireSpec(cls)[0]); }
    public int getSeatsPerCoach(String cls) throws RailGuardException { return Integer.parseInt(requireSpec(cls)[1]); }
    public double getRatePerKm(String cls) throws RailGuardException { return Double.parseDouble(requireSpec(cls)[2]); }
    public int getRacCapacity(String cls) throws RailGuardException { return Integer.parseInt(requireSpec(cls)[3]); }
    public int getWlCapacity(String cls) throws RailGuardException { return Integer.parseInt(requireSpec(cls)[4]); }

    public String getTrainNo() { return trainNo; }
    public String getName() { return name; }
    public String getRouteId() { return routeId; }
    public String getDepartureTime() { return departureTime; }
    public String getArrivalTime() { return arrivalTime; }
    public String getStatus() { return status; }
    public Map<String, String> getClassConfigs() { return Collections.unmodifiableMap(classConfigs); }

    public void setName(String name) throws RailGuardException { this.name = Validator.requireNonEmpty(name, "Name"); }
    public void setDepartureTime(String dep) throws RailGuardException { Validator.parseTimeToMinutes(dep); this.departureTime = dep; }
    public void setArrivalTime(String arr) throws RailGuardException { Validator.parseTimeToMinutes(arr); this.arrivalTime = arr; }

    @Override
    public int compareTo(Train other) {
        int cmp = this.departureTime.compareTo(other.departureTime);
        return cmp != 0 ? cmp : this.trainNo.compareTo(other.trainNo);
    }

    public String[] toCsvRow() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : classConfigs.entrySet()) {
            if (sb.length() > 0) sb.append('|');
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return new String[] { trainNo, name, routeId, departureTime, arrivalTime, status, sb.toString() };
    }

    public static Train fromCsvRow(String[] r) throws RailGuardException {
        if (r == null || r.length != 7) throw new RailGuardException("Invalid train row.");
        LinkedHashMap<String, String> cfg = new LinkedHashMap<>();
        for (String entry : r[6].split("\\|")) {
            int eq = entry.indexOf('=');
            if (eq <= 0 || eq == entry.length() - 1) throw new RailGuardException("Bad class config: " + entry);
            cfg.put(entry.substring(0, eq).trim().toUpperCase(), entry.substring(eq + 1).trim());
        }
        return new Train(r[0], r[1], r[2], r[3], r[4], r[5], cfg);
    }
}