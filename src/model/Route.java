package model;

import exception.RailGuardException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import util.Validator;

/**
 * Ordered railway route with cumulative station distances (km), coverage checks, and CSV serialization.
 */
public class Route {

    private final String routeId;
    private final LinkedHashMap<String, Integer> stops;

    public Route(String routeId, LinkedHashMap<String, Integer> stops) throws RailGuardException {
        this.routeId = Validator.requireNonEmpty(routeId, "Route ID").toUpperCase();
        if (stops == null || stops.size() < 2) {
            throw new RailGuardException("Route needs at least 2 stations.");
        }
        this.stops = new LinkedHashMap<>();
        int prevKm = -1;
        for (Map.Entry<String, Integer> e : stops.entrySet()) {
            String st = Validator.requireNonEmpty(e.getKey(), "Station").toUpperCase();
            int km = e.getValue();
            if (km < 0 || km <= prevKm) {
                throw new RailGuardException("Distances must strictly increase.");
            }
            this.stops.put(st, km);
            prevKm = km;
        }
    }

    public String getRouteId() { return routeId; }
    public List<String> getStopNames() { return new ArrayList<>(stops.keySet()); }

    public boolean covers(String fromStation, String toStation) {
        if (fromStation == null || toStation == null) return false;
        Integer dFrom = stops.get(fromStation.trim().toUpperCase());
        Integer dTo = stops.get(toStation.trim().toUpperCase());
        return dFrom != null && dTo != null && dTo > dFrom;
    }

    public int distanceBetween(String fromStation, String toStation) throws RailGuardException {
        String from = Validator.requireNonEmpty(fromStation, "From station").toUpperCase();
        String to = Validator.requireNonEmpty(toStation, "To station").toUpperCase();
        if (!covers(from, to)) {
            throw new RailGuardException("Route " + routeId + " does not cover " + from + " -> " + to);
        }
        return stops.get(to) - stops.get(from);
    }

    public String formatStops() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : stops.entrySet()) {
            if (sb.length() > 0) sb.append(" -> ");
            sb.append(e.getKey()).append("(").append(e.getValue()).append("km)");
        }
        return sb.toString();
    }

    public String serializeStops() {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : stops.entrySet()) {
            if (sb.length() > 0) sb.append('|');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    public static Route parse(String routeId, String stopsText) throws RailGuardException {
        LinkedHashMap<String, Integer> map = new LinkedHashMap<>();
        for (String p : stopsText.split("\\|")) {
            int colon = p.indexOf(':');
            if (colon <= 0 || colon == p.length() - 1) {
                throw new RailGuardException("Bad route stop: " + p);
            }
            map.put(p.substring(0, colon).trim().toUpperCase(),
                    Validator.parseIntSafe(p.substring(colon + 1), -1));
        }
        return new Route(routeId, map);
    }
}
