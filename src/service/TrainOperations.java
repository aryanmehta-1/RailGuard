package service;

import exception.RailGuardException;
import java.util.List;
import java.util.TreeSet;
import model.Route;
import model.Train;

/**
 * Abstraction defining train management, route lookup, and dynamic fare calculation operations.
 */
public interface TrainOperations {
    void addTrain(Train t) throws RailGuardException;
    void updateTrain(Train t) throws RailGuardException;
    Train findTrain(String trainNo) throws RailGuardException;
    List<Train> searchTrains(String from, String to);
    TreeSet<String> getAllStations();
    void saveRoute(Route r) throws RailGuardException;
    Route findRoute(String routeId) throws RailGuardException;
    List<Route> getAllRoutes();
    double calculateFare(int distanceKm, double ratePerKm, double occupancyRatio, String journeyDate) throws RailGuardException;
    String buildFareBreakdown(int distanceKm, double ratePerKm, double occupancyRatio, String journeyDate) throws RailGuardException;
}