package main;

import exception.RailGuardException;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import model.Admin;
import model.Passenger;
import model.Route;
import model.Train;
import model.User;
import service.BookingService;
import service.TrainService;
import util.BookingSimulation;
import util.DatabaseHelper;
import util.FileHelper;
import util.Validator;

/**
 * Main application entry point: loads CSV/MySQL state, seeds defaults, and dispatches console menus.
 */
public class RailGuardApplication {

    private static final File USERS_FILE = new File("data/users.csv");
    private static final Map<String, User> USERS = new LinkedHashMap<>();
    private static long userSeq = 1000;

    public static void main(String[] args) {
        new File("data").mkdirs();
        try {
            loadUsers();
            TrainService trainService = new TrainService();
            BookingService bookingService = new BookingService(trainService);
            seedDefaults(trainService);
            DatabaseHelper.initDatabase(USERS.values(), trainService.getAllTrains(),
                    bookingService.getAllBookings(), bookingService.getAllRefunds());

            Scanner sc = new Scanner(System.in);
            PassengerMenu passengerMenu = new PassengerMenu(sc, trainService, bookingService);
            AdminMenu adminMenu = new AdminMenu(sc, trainService, bookingService);

            while (true) {
                System.out.println("\n=====================================================");
                System.out.println("  RAILGUARD - Intelligent Railway Reservation System ");
                System.out.println("=====================================================");
                System.out.println(" 1. Passenger Registration");
                System.out.println(" 2. Passenger Login");
                System.out.println(" 3. Admin Login");
                System.out.println(" 4. Public Train Search");
                System.out.println(" 5. Concurrent Booking Demo (Multithreading)");
                System.out.println(" 6. Database Status & Records (JDBC)");
                System.out.println(" 7. Exit");
                System.out.print("Select option: ");

                int choice = Validator.parseIntSafe(sc.nextLine(), -1);
                try {
                    if (choice == 1) registerPassenger(sc);
                    else if (choice == 2) loginUser(sc, false, passengerMenu, adminMenu);
                    else if (choice == 3) loginUser(sc, true, passengerMenu, adminMenu);
                    else if (choice == 4) publicTrainSearch(sc, trainService);
                    else if (choice == 5) BookingSimulation.runDemo(bookingService);
                    else if (choice == 6) showDatabaseMenu(sc, trainService, bookingService);
                    else if (choice == 7) break;
                    else System.out.println("Invalid choice. Please select 1-7.");
                } catch (RailGuardException e) {
                    System.out.println("[ERROR] " + e.getMessage());
                }
            }
            System.out.println("Thank you for using RailGuard. Goodbye!");
        } catch (RailGuardException e) {
            System.out.println("[FATAL STARTUP ERROR] " + e.getMessage());
        }
    }

    private static void registerPassenger(Scanner sc) throws RailGuardException {
        System.out.print("Full Name: "); String name = sc.nextLine();
        System.out.print("Email: "); String email = Validator.validateEmail(sc.nextLine());
        for (User u : USERS.values()) {
            if (u.getEmail().equalsIgnoreCase(email)) {
                throw new RailGuardException("Email already registered: " + email);
            }
        }
        System.out.print("10-digit Phone: "); String phone = sc.nextLine();
        System.out.print("Password: "); String pass = Validator.requireNonEmpty(sc.nextLine(), "Password");
        System.out.print("Age: "); int age = Validator.parseIntSafe(sc.nextLine(), -1);
        System.out.print("Gender (M/F/O): "); String gender = sc.nextLine();
        System.out.print("Default Berth Preference (LB/MB/UB/SL/SU/NONE): "); String pref = sc.nextLine();

        Passenger p = new Passenger("P" + (++userSeq), name, email, phone, pass, age, gender, pref);
        USERS.put(p.getUserId(), p);
        saveUsers();
        System.out.println("Registration successful! Your Passenger ID: " + p.getUserId());
    }

    private static void showDatabaseMenu(Scanner sc, TrainService ts, BookingService bs) {
        if (!DatabaseHelper.isConnected()) {
            System.out.print("Enter MySQL root password to connect (or press Enter to skip): ");
            String pass = sc.nextLine();
            if (!pass.isEmpty()) {
                DatabaseHelper.setPasswordAndRetry(pass, USERS.values(), ts.getAllTrains(),
                        bs.getAllBookings(), bs.getAllRefunds());
            }
        }
        DatabaseHelper.showDatabaseSummary();
    }

    private static void loginUser(Scanner sc, boolean adminLogin, PassengerMenu pMenu, AdminMenu aMenu)
            throws RailGuardException {
        System.out.print(adminLogin ? "Admin Email: " : "Email: ");
        String email = Validator.validateEmail(sc.nextLine());
        System.out.print(adminLogin ? "Admin Password: " : "Password: ");
        String pass = sc.nextLine();

        User found = null;
        for (User u : USERS.values()) {
            if (u.getEmail().equalsIgnoreCase(email)) { found = u; break; }
        }
        if (found == null || !found.getCredential().equals(pass)) {
            throw new RailGuardException("Invalid email or password.");
        }
        if (adminLogin && !(found instanceof Admin)) {
            System.out.println("Access denied: not an Admin account.");
        } else if (!adminLogin && !(found instanceof Passenger)) {
            System.out.println("This account is an Admin account. Please use option 3.");
        } else if (adminLogin) {
            aMenu.show((Admin) found);
        } else {
            pMenu.show((Passenger) found);
        }
    }

    public static void saveUsers() throws RailGuardException {
        List<String[]> rows = new ArrayList<>();
        for (User u : USERS.values()) {
            rows.add(u.toCsvRow());
            DatabaseHelper.saveUser(u);
        }
        FileHelper.writeRecords(USERS_FILE, "users", 9, rows);
    }

    private static void loadUsers() throws RailGuardException {
        USERS.clear();
        for (String[] row : FileHelper.readRecords(USERS_FILE, "users", 9)) {
            User u = User.fromCsvRow(row);
            USERS.put(u.getUserId(), u);
            long num = FileHelper.extractNumber(u.getUserId());
            if (num > userSeq) userSeq = num;
        }
    }

    private static void publicTrainSearch(Scanner sc, TrainService trainService) throws RailGuardException {
        System.out.println("Stations: " + String.join(", ", trainService.getAllStations()));
        System.out.print("From Station: "); String from = sc.nextLine().trim().toUpperCase();
        System.out.print("To Station: "); String to = sc.nextLine().trim().toUpperCase();
        List<Train> found = trainService.searchTrains(from, to);
        if (found.isEmpty()) {
            System.out.println("No trains found for " + from + " -> " + to);
            return;
        }
        String today = Validator.today();
        int nowMin = Validator.minuteOfDay();
        for (Train t : found) {
            int km = trainService.findRoute(t.getRouteId()).distanceBetween(from, to);
            String nextDate = nowMin < Validator.parseTimeToMinutes(t.getDepartureTime())
                    ? today : Validator.addDays(today, 1);
            System.out.printf(" %s | %-18s | Dep: %s Arr: %s | Dist: %d km | Date: %s | Classes: %s%n",
                    t.getTrainNo(), t.getName(), t.getDepartureTime(), t.getArrivalTime(),
                    km, nextDate, String.join(", ", t.getClassConfigs().keySet()));
        }
    }

    private static void seedDefaults(TrainService trainService) throws RailGuardException {
        boolean hasAdmin = false;
        for (User u : USERS.values()) if (u instanceof Admin) hasAdmin = true;
        if (!hasAdmin) {
            Admin admin = new Admin("ADM1001", "System Admin", "admin@railguard.edu",
                    "9999999999", "admin123", 35, "M", "OPERATIONS");
            USERS.put(admin.getUserId(), admin);
            saveUsers();
        }
        if (trainService.getAllRoutes().isEmpty()) {
            String[][] routes = {
                {"R1", "DEL:0|AMB:200|CHD:250|LDH:310|ASR:450"},
                {"R2", "DEL:0|JPR:300|UDZ:660|ADI:930|MUM:1380"},
                {"R3", "CHD:0|DEL:250|AGR:450|GWL:570|BPL:950"},
                {"R4", "ASR:0|LDH:140|CHD:200|AMB:250|DEL:450"},
                {"R5", "MUM:0|ADI:450|UDZ:720|JPR:1080|DEL:1380"}
            };
            for (String[] r : routes) trainService.saveRoute(Route.fromCsvRow(r));
        }
        if (trainService.getAllTrainsEmpty()) {
            addDefaultTrain(trainService, "12001", "Shatabdi Express", "R1", "07:15", "13:30", true);
            addDefaultTrain(trainService, "12952", "Rajdhani Express", "R2", "16:30", "08:35", false);
            addDefaultTrain(trainService, "12014", "Chandigarh Mail",  "R3", "06:00", "19:45", false);
            addDefaultTrain(trainService, "12002", "Shatabdi Return",  "R4", "15:00", "21:15", true);
            addDefaultTrain(trainService, "12951", "Rajdhani Return",  "R5", "17:00", "09:05", false);
        }
    }

    private static void addDefaultTrain(TrainService ts, String no, String name, String route,
                                        String dep, String arr, boolean with2A) throws RailGuardException {
        LinkedHashMap<String, String> cfg = new LinkedHashMap<>();
        cfg.put("SL", "2x8@1.2/R2/W4");
        cfg.put("3A", "1x8@2.4/R2/W3");
        if (with2A) cfg.put("2A", "1x5@3.2/R2/W3");
        ts.addTrain(new Train(no, name, route, dep, arr, Train.STATUS_ACTIVE, cfg));
    }
}