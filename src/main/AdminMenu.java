package main;

import exception.InvalidInputException;
import exception.RailGuardException;
import java.util.LinkedHashMap;
import java.util.Scanner;
import model.Admin;
import model.Route;
import model.Train;
import service.ReportService;
import service.TrainOperations;
import util.Validator;

public class AdminMenu {

    private final Scanner scanner;
    private final TrainOperations trainOps;
    private final ReportService reportService;

    public AdminMenu(Scanner scanner, TrainOperations trainOps, ReportService reportService) {
        this.scanner = scanner;
        this.trainOps = trainOps;
        this.reportService = reportService;
    }

    public void show(Admin admin) {
        while (true) {
            System.out.println("\n================ ADMIN MENU (" + admin.getName() + ") ================");
            System.out.println(" 1. Add Train");
            System.out.println(" 2. Update Train");
            System.out.println(" 3. View Refund Reports");
            System.out.println(" 4. Logout");
            System.out.print("Select option: ");

            int choice = Validator.parseIntSafe(scanner.nextLine(), -1);
            try {
                switch (choice) {
                    case 1: handleAddTrain(); break;
                    case 2: handleUpdateTrain(); break;
                    case 3: handleRefundReports(); break;
                    case 4:
                        System.out.println("Admin logged out.");
                        return;
                    default:
                        System.out.println("Invalid option. Choose 1-4.");
                }
            } catch (RailGuardException | InvalidInputException e) {
                System.out.println("[ERROR] " + e.getMessage());
            }
        }
    }

    private void handleAddTrain() throws RailGuardException {
        System.out.println("--- Available Routes ---");
        for (Route r : trainOps.getAllRoutes()) {
            System.out.println(" " + r.getRouteId() + ": " + r.formatStops());
        }
        System.out.print("Train Number (e.g., 12999): ");
        String no = scanner.nextLine().trim();
        System.out.print("Train Name: ");
        String name = scanner.nextLine().trim();
        System.out.print("Route ID (e.g., R1): ");
        String routeId = scanner.nextLine().trim().toUpperCase();
        System.out.print("Departure Time (HH:mm): ");
        String dep = scanner.nextLine().trim();
        System.out.print("Arrival Time (HH:mm): ");
        String arr = scanner.nextLine().trim();
        System.out.print("Class config (e.g., SL=2x8@1.2/R2/W4|3A=1x8@2.5/R2/W3): ");
        String rawCfg = scanner.nextLine().trim();

        LinkedHashMap<String, String> cfg = new LinkedHashMap<>();
        for (String part : rawCfg.split("\\|")) {
            int eq = part.indexOf('=');
            if (eq <= 0 || eq == part.length() - 1) {
                throw new InvalidInputException("Invalid class config entry: " + part);
            }
            cfg.put(part.substring(0, eq).trim().toUpperCase(), part.substring(eq + 1).trim());
        }
        Train t = new Train(no, name, routeId, dep, arr, Train.STATUS_ACTIVE, cfg);
        trainOps.addTrain(t);
        System.out.println("Train added successfully: " + t.getTrainNo());
    }

    private void handleUpdateTrain() throws RailGuardException {
        System.out.print("Train Number to update: ");
        Train t = trainOps.findTrain(scanner.nextLine().trim());
        System.out.print("New Name (Enter to keep " + t.getName() + "): ");
        String name = scanner.nextLine().trim();
        if (!name.isEmpty()) t.setName(name);
        System.out.print("New Departure HH:mm (Enter to keep " + t.getDepartureTime() + "): ");
        String dep = scanner.nextLine().trim();
        if (!dep.isEmpty()) t.setDepartureTime(dep);
        System.out.print("New Arrival HH:mm (Enter to keep " + t.getArrivalTime() + "): ");
        String arr = scanner.nextLine().trim();
        if (!arr.isEmpty()) t.setArrivalTime(arr);
        trainOps.updateTrain(t);
        System.out.println("Train updated successfully.");
    }

    private void handleRefundReports() {
        System.out.print("Filter by type (CANCELLATION / DELAY / Enter for ALL): ");
        String filter = scanner.nextLine().trim();
        System.out.println(reportService.buildRefundReport(filter));
    }
}
