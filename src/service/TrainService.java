package service;

import exception.RailGuardException;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import model.Route;
import model.Train;
import util.DatabaseHelper;
import util.FileHelper;
import util.Validator;

/**
 * TrainOperations implementation managing CSV-backed trains, routes, station search, and dynamic fare breakdowns.
 */
public class TrainService implements TrainOperations {

    private final File trainsFile = new File("data/trains.csv");
    private final File routesFile = new File("data/routes.csv");
    private final Map<String, Train> trains = new LinkedHashMap<>();
    private final Map<String, Route> routes = new LinkedHashMap<>();

    public TrainService() throws RailGuardException {
        for (String[] r : FileHelper.readRecords(routesFile, "routes", 2)) {
            Route route = Route.fromCsvRow(r);
            routes.put(route.getRouteId(), route);
        }
        for (String[] r : FileHelper.readRecords(trainsFile, "trains", 7)) {
            Train train = Train.fromCsvRow(r);
            trains.put(train.getTrainNo(), train);
        }
    }

    @Override
    public void addTrain(Train t) throws RailGuardException {
        if (trains.containsKey(t.getTrainNo())) throw new RailGuardException("Train already exists: " + t.getTrainNo());
        if (!routes.containsKey(t.getRouteId())) throw new RailGuardException("Route not found: " + t.getRouteId());
        trains.put(t.getTrainNo(), t);
        saveTrains();
        DatabaseHelper.saveTrain(t);
    }

    @Override
    public void updateTrain(Train t) throws RailGuardException {
        if (!trains.containsKey(t.getTrainNo())) throw new RailGuardException("Train not found: " + t.getTrainNo());
        trains.put(t.getTrainNo(), t);
        saveTrains();
        DatabaseHelper.saveTrain(t);
    }

    private void saveTrains() throws RailGuardException {
        List<String[]> rows = new ArrayList<>();
        for (Train t : trains.values()) rows.add(t.toCsvRow());
        FileHelper.writeRecords(trainsFile, "trains", 7, rows);
    }

    @Override
    public Train findTrain(String trainNo) throws RailGuardException {
        Train t = trainNo == null ? null : trains.get(trainNo.trim().toUpperCase());
        if (t == null) throw new RailGuardException("Train not found: " + trainNo);
        return t;
    }

    @Override
    public List<Train> searchTrains(String from, String to) {
        List<Train> matches = new ArrayList<>();
        if (from == null || to == null) return matches;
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
        for (Route r : routes.values()) stations.addAll(r.getStopNames());
        return stations;
    }

    @Override
    public void saveRoute(Route r) throws RailGuardException {
        routes.put(r.getRouteId(), r);
        List<String[]> rows = new ArrayList<>();
        for (Route rt : routes.values()) rows.add(rt.toCsvRow());
        FileHelper.writeRecords(routesFile, "routes", 2, rows);
    }

    @Override
    public Route findRoute(String routeId) throws RailGuardException {
        Route r = routeId == null ? null : routes.get(routeId.trim().toUpperCase());
        if (r == null) throw new RailGuardException("Route not found: " + routeId);
        return r;
    }

    @Override
    public List<Route> getAllRoutes() { return new ArrayList<>(routes.values()); }
    public List<Train> getAllTrains() { return new ArrayList<>(trains.values()); }
    public boolean getAllTrainsEmpty() { return trains.isEmpty(); }

    private double[] computeFareParts(int km, double rate, double occupancy, String journeyDate)
            throws RailGuardException {
        double base = Math.max(50.0, km * rate);
        double demand = occupancy >= 0.90 ? 15 : (occupancy >= 0.75 ? 10 : (occupancy >= 0.50 ? 5 : 0));
        int month = Validator.extractMonth(journeyDate);
        double peak = (month == 5 || month == 6 || month == 12) ? 5.0 : 0.0;
        long daysAhead = Validator.daysBetween(Validator.today(), journeyDate);
        double tatkal = (daysAhead >= 0 && daysAhead <= 2) ? 10.0 : 0.0;
        double uplift = Math.min(30.0, demand + peak + tatkal);
        double total = Math.round(base * (1.0 + uplift / 100.0));
        return new double[] { base, demand, peak, tatkal, uplift, total };
    }

    @Override
    public double calculateFare(int km, double rate, double occ, String date) throws RailGuardException {
        return computeFareParts(km, rate, occ, date)[5];
    }

    @Override
    public String buildFareBreakdown(int km, double rate, double occ, String date) throws RailGuardException {
        double[] p = computeFareParts(km, rate, occ, date);
        return String.format("Base=%.0f|Demand=+%.0f%%|Peak=+%.0f%%|Tatkal=+%.0f%%|TotalUplift=+%.0f%%|Final=%.0f",
                p[0], p[1], p[2], p[3], p[4], p[5]);
    }
}