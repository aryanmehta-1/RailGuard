package service;

import exception.RailGuardException;
import java.util.List;
import java.util.TreeSet;
import model.Route;
import model.Train;

public interface TrainOperations {
    void addTrain(Train t) throws RailGuardException;
    void updateTrain(Train t) throws RailGuardException;
    Train findTrain(String trainNo) throws RailGuardException;
    List<Train> searchTrains(String from, String to);
    TreeSet<String> getAllStations();
    void saveRoute(Route r) throws RailGuardException;
    Route findRoute(String routeId) throws RailGuardException;
    List<Route> getAllRoutes();
}
