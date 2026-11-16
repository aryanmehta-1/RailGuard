package model;

import exception.InvalidInputException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import util.Validator;

/**
 * Ordered sequence of railway stations and cumulative distances (in km).
 * Uses LinkedHashMap to preserve station sequence along the route.
 */
public class Route {

    private final String routeId;
    private final LinkedHashMap<String, Integer> stops;

    public Route(String routeId, LinkedHashMap<String, Integer> stops) {
        this.routeId = Validator.requireNonEmpty(routeId, "Route ID").toUpperCase();
        if (stops == null || stops.size() < 2) {
            throw new InvalidInputException("Route must have at least 2 stations.");
        }
        this.stops = new LinkedHashMap<>();
        int prevKm = -1;
        for (Map.Entry<String, Integer> e : stops.entrySet()) {
            String st = Validator.requireNonEmpty(e.getKey(), "Station").toUpperCase();
            int km = e.getValue();
            if (km < 0 || km <= prevKm) {
                throw new InvalidInputException("Route distances must be strictly increasing.");
            }
            this.stops.put(st, km);
            prevKm = km;
        }
    }

    public String getRouteId() {
        return routeId;
    }

    public List<String> getStopNames() {
        return Collections.unmodifiableList(new ArrayList<>(stops.keySet()));
    }

    public Map<String, Integer> getStops() {
        return Collections.unmodifiableMap(stops);
    }

    public String getSource() {
        return stops.keySet().iterator().next();
    }

    public String getDestination() {
        String last = "";
        for (String s : stops.keySet()) {
            last = s;
        }
        return last;
    }

    public boolean covers(String fromStation, String toStation) {
        if (fromStation == null || toStation == null) return false;
        String from = fromStation.trim().toUpperCase();
        String to = toStation.trim().toUpperCase();
        Integer dFrom = stops.get(from);
        Integer dTo = stops.get(to);
        return dFrom != null && dTo != null && dTo > dFrom;
    }

    public int distanceBetween(String fromStation, String toStation) {
        String from = Validator.requireNonEmpty(fromStation, "From station").toUpperCase();
        String to = Validator.requireNonEmpty(toStation, "To station").toUpperCase();
        Integer dFrom = stops.get(from);
        Integer dTo = stops.get(to);
        if (dFrom == null || dTo == null || dTo <= dFrom) {
            throw new InvalidInputException("Route " + routeId + " does not cover " + from + " -> " + to);
        }
        return dTo - dFrom;
    }

    public String formatStops() {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, Integer> e : stops.entrySet()) {
            if (!first) sb.append(" -> ");
            sb.append(e.getKey()).append("(").append(e.getValue()).append("km)");
            first = false;
        }
        return sb.toString();
    }

    public String[] toCsvRow() {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, Integer> e : stops.entrySet()) {
            if (!first) sb.append('|');
            sb.append(e.getKey()).append(':').append(e.getValue());
            first = false;
        }
        return new String[] { routeId, sb.toString() };
    }

    public static Route fromCsvRow(String[] r) {
        if (r == null || r.length != 2) {
            throw new InvalidInputException("Invalid route row.");
        }
        String[] parts = r[1].split("\\|");
        LinkedHashMap<String, Integer> map = new LinkedHashMap<>();
        for (String p : parts) {
            int colon = p.indexOf(':');
            if (colon <= 0 || colon == p.length() - 1) {
                throw new InvalidInputException("Malformed stop token: " + p);
            }
            String station = p.substring(0, colon).trim().toUpperCase();
            int km = Integer.parseInt(p.substring(colon + 1).trim());
            map.put(station, km);
        }
        return new Route(r[0], map);
    }
}
