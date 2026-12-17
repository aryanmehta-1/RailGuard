package service;

import exception.RailGuardException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import model.Route;
import model.Train;
import util.DatabaseHelper;
import util.Validator;

/**
 * TrainOperations implementation managing CSV-backed trains, routes, station search, and dynamic fare breakdowns.
 */
public class TrainService implements TrainOperations {

    private final Map<String, Train> trains = new LinkedHashMap<>();
    private final Map<String, Route> routes = new LinkedHashMap<>();

    public TrainService() throws RailGuardException {
        for (Route route : DatabaseHelper.loadRoutes()) {
            routes.put(route.getRouteId(), route);
        }
        for (Train train : DatabaseHelper.loadTrains()) {
            trains.put(train.getTrainNo(), train);
        }
    }

    @Override
    public void addTrain(Train t) throws RailGuardException {
        if (trains.containsKey(t.getTrainNo())) {
            throw new RailGuardException("Train already exists: " + t.getTrainNo());
        }
        if (!routes.containsKey(t.getRouteId())) {
            throw new RailGuardException("Route not found: " + t.getRouteId());
        }
        trains.put(t.getTrainNo(), t);
        DatabaseHelper.saveTrain(t);
    }

    @Override
    public void updateTrain(Train t) throws RailGuardException {
        if (!trains.containsKey(t.getTrainNo())) {
            throw new RailGuardException("Train not found: " + t.getTrainNo());
        }
        trains.put(t.getTrainNo(), t);
        DatabaseHelper.saveTrain(t);
    }

    @Override
    public Train findTrain(String trainNo) throws RailGuardException {
        Train t = (trainNo == null) ? null : trains.get(trainNo.trim().toUpperCase());
        if (t == null) {
            throw new RailGuardException("Train not found: " + trainNo);
        }
        return t;
    }

    @Override
    public List<Train> searchTrains(String from, String to) {
        List<Train> matches = new ArrayList<>();
        if (from == null || to == null) {
            return matches;
        }
        for (Train t : trains.values()) {
            Route r = routes.get(t.getRouteId());
            if (Train.STATUS_ACTIVE.equals(t.getStatus()) && r != null && r.covers(from, to)) {
                matches.add(t);
            }
        }
        Collections.sort(matches);
        return matches;
    }

    @Override
    public TreeSet<String> getAllStations() {
        TreeSet<String> stations = new TreeSet<>();
        for (Route r : routes.values()) {
            stations.addAll(r.getStopNames());
        }
        return stations;
    }

    @Override
    public void saveRoute(Route r) throws RailGuardException {
        routes.put(r.getRouteId(), r);
        DatabaseHelper.saveRoute(r);
    }

    @Override
    public Route findRoute(String routeId) throws RailGuardException {
        Route r = (routeId == null) ? null : routes.get(routeId.trim().toUpperCase());
        if (r == null) {
            throw new RailGuardException("Route not found: " + routeId);
        }
        return r;
    }

    @Override
    public List<Route> getAllRoutes() { return new ArrayList<>(routes.values()); }
    public boolean getAllTrainsEmpty() { return trains.isEmpty(); }

    private double getDemandPercent(double occupancy) {
        if (occupancy >= 0.90) return 15.0;
        if (occupancy >= 0.75) return 10.0;
        if (occupancy >= 0.50) return 5.0;
        return 0.0;
    }

    private double getPeakPercent(String journeyDate) throws RailGuardException {
        int month = Validator.extractMonth(journeyDate);
        if (month == 5 || month == 6 || month == 12) {
            return 5.0;
        }
        return 0.0;
    }

    private double getTatkalPercent(String journeyDate) throws RailGuardException {
        long daysAhead = Validator.daysBetween(Validator.today(), journeyDate);
        if (daysAhead >= 0 && daysAhead <= 2) {
            return 10.0;
        }
        return 0.0;
    }

    @Override
    public double calculateFare(int km, double rate, double occ, String date) throws RailGuardException {
        double base = Math.max(50.0, km * rate);
        double totalUplift = getDemandPercent(occ) + getPeakPercent(date) + getTatkalPercent(date);
        double cappedUplift = Math.min(30.0, totalUplift);
        return Math.round(base * (1.0 + cappedUplift / 100.0));
    }

    @Override
    public String buildFareBreakdown(int km, double rate, double occ, String date) throws RailGuardException {
        double base = Math.max(50.0, km * rate);
        double demand = getDemandPercent(occ);
        double peak = getPeakPercent(date);
        double tatkal = getTatkalPercent(date);
        double uplift = Math.min(30.0, demand + peak + tatkal);
        double finalFare = Math.round(base * (1.0 + uplift / 100.0));
        return String.format("Base=%.0f|Demand=+%.0f%%|Peak=+%.0f%%|Tatkal=+%.0f%%|TotalUplift=+%.0f%%|Final=%.0f",
                base, demand, peak, tatkal, uplift, finalFare);
    }
}
