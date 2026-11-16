package service;

import dao.Repository;
import exception.RailGuardException;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Collectors;
import model.Route;
import model.Train;
import util.FileHelper;

public class TrainService implements TrainOperations {

    private final Repository<Train> trainRepo;
    private final Repository<Route> routeRepo;
    private final File auditFile;

    public TrainService(Repository<Train> trainRepo, Repository<Route> routeRepo, File auditFile) {
        this.trainRepo = trainRepo;
        this.routeRepo = routeRepo;
        this.auditFile = auditFile;
    }

    @Override
    public void addTrain(Train t) throws RailGuardException {
        if (trainRepo.findById(t.getTrainNo()) != null) {
            throw new RailGuardException("DUPLICATE_TRAIN", "Train already exists: " + t.getTrainNo());
        }
        if (routeRepo.findById(t.getRouteId()) == null) {
            throw new RailGuardException("MISSING_ROUTE", "Route does not exist: " + t.getRouteId());
        }
        trainRepo.save(t);
        FileHelper.appendAudit(auditFile, "TRAIN_ADD", t.getTrainNo() + " " + t.getName());
    }

    @Override
    public void updateTrain(Train t) throws RailGuardException {
        if (trainRepo.findById(t.getTrainNo()) == null) {
            throw new RailGuardException("TRAIN_NOT_FOUND", "Train not found: " + t.getTrainNo());
        }
        if (routeRepo.findById(t.getRouteId()) == null) {
            throw new RailGuardException("MISSING_ROUTE", "Route does not exist: " + t.getRouteId());
        }
        trainRepo.save(t);
        FileHelper.appendAudit(auditFile, "TRAIN_UPDATE", t.getTrainNo());
    }

    @Override
    public Train findTrain(String trainNo) throws RailGuardException {
        Train t = trainRepo.findById(trainNo == null ? null : trainNo.trim().toUpperCase());
        if (t == null) {
            throw new RailGuardException("TRAIN_NOT_FOUND", "Train not found: " + trainNo);
        }
        return t;
    }

    @Override
    public List<Train> searchTrains(String from, String to) {
        if (from == null || to == null) return new ArrayList<>();
        return trainRepo.findAll().stream()
                .filter(t -> Train.STATUS_ACTIVE.equals(t.getStatus()))
                .filter(t -> {
                    Route r = routeRepo.findById(t.getRouteId());
                    return r != null && r.covers(from, to);
                })
                .sorted()
                .collect(Collectors.toList());
    }

    @Override
    public TreeSet<String> getAllStations() {
        TreeSet<String> stations = new TreeSet<>();
        for (Route r : routeRepo.findAll()) {
            stations.addAll(r.getStopNames());
        }
        return stations;
    }

    @Override
    public void saveRoute(Route r) throws RailGuardException {
        routeRepo.save(r);
        FileHelper.appendAudit(auditFile, "ROUTE_SAVE", r.getRouteId());
    }

    @Override
    public Route findRoute(String routeId) throws RailGuardException {
        Route r = routeRepo.findById(routeId == null ? null : routeId.trim().toUpperCase());
        if (r == null) {
            throw new RailGuardException("ROUTE_NOT_FOUND", "Route not found: " + routeId);
        }
        return r;
    }

    @Override
    public List<Route> getAllRoutes() {
        return routeRepo.findAll();
    }
}
