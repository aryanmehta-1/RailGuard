package main;

import dao.FileRepository;
import dao.Repository;
import exception.InvalidInputException;
import exception.RailGuardException;
import java.io.File;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Scanner;
import java.util.TreeSet;
import model.Admin;
import model.Booking;
import model.DelayEvent;
import model.Passenger;
import model.Refund;
import model.Route;
import model.SeatInventory;
import model.Train;
import model.User;
import model.WaitlistEntry;
import service.AccountService;
import service.BookingService;
import service.CancellationService;
import service.ConsistencyChecker;
import service.DisruptionService;
import service.FareService;
import service.ReportService;
import service.SeatAllocationService;
import service.TrainService;
import service.WaitlistService;
import util.BackupManager;
import util.FileHelper;
import util.Validator;

public class RailGuardApplication {

    public static void main(String[] args) {
        File dataDir = new File("data");
        File backupDir = new File("backup");
        if (!dataDir.exists()) dataDir.mkdirs();
        if (!backupDir.exists()) backupDir.mkdirs();
        File auditFile = new File(dataDir, "audit_log.txt");

        BackupManager backupManager = new BackupManager(dataDir, backupDir, auditFile);

        FileRepository<User> userRepo = new FileRepository<>(
                new File(dataDir, "users.csv"), "users", 9,
                User::getUserId, User::toCsvRow, User::fromCsvRow, auditFile, backupManager);
        FileRepository<Route> routeRepo = new FileRepository<>(
                new File(dataDir, "routes.csv"), "routes", 2,
                Route::getRouteId, Route::toCsvRow, Route::fromCsvRow, auditFile, backupManager);
        FileRepository<Train> trainRepo = new FileRepository<>(
                new File(dataDir, "trains.csv"), "trains", 7,
                Train::getTrainNo, Train::toCsvRow, Train::fromCsvRow, auditFile, backupManager);
        FileRepository<SeatInventory> inventoryRepo = new FileRepository<>(
                new File(dataDir, "inventory.csv"), "inventory", 8,
                SeatInventory::getKey, SeatInventory::toCsvRow, SeatInventory::fromCsvRow, auditFile, backupManager);
        FileRepository<Booking> bookingRepo = new FileRepository<>(
                new File(dataDir, "bookings.csv"), "bookings", 22,
                Booking::getPnr, Booking::toCsvRow, Booking::fromCsvRow, auditFile, backupManager);
        FileRepository<WaitlistEntry> waitlistRepo = new FileRepository<>(
                new File(dataDir, "waitlist.csv"), "waitlist", 10,
                WaitlistEntry::getEntryId, WaitlistEntry::toCsvRow, WaitlistEntry::fromCsvRow, auditFile, backupManager);
        FileRepository<Refund> refundRepo = new FileRepository<>(
                new File(dataDir, "refunds.csv"), "refunds", 9,
                Refund::getRefundId, Refund::toCsvRow, Refund::fromCsvRow, auditFile, backupManager);
        FileRepository<DelayEvent> delayRepo = new FileRepository<>(
                new File(dataDir, "delays.csv"), "delays", 8,
                DelayEvent::getDelayId, DelayEvent::toCsvRow, DelayEvent::fromCsvRow, auditFile, backupManager);

        try {
            FileHelper.recoverInterruptedWrites(dataDir, auditFile);
            userRepo.reload();
            routeRepo.reload();
            trainRepo.reload();
            inventoryRepo.reload();
            bookingRepo.reload();
            waitlistRepo.reload();
            refundRepo.reload();
            delayRepo.reload();

            AccountService accountService = new AccountService(userRepo, auditFile);
            TrainService trainService = new TrainService(trainRepo, routeRepo, auditFile);
            FareService fareService = new FareService();
            SeatAllocationService seatAllocationService = new SeatAllocationService();
            WaitlistService waitlistService = new WaitlistService(
                    waitlistRepo, bookingRepo, inventoryRepo, seatAllocationService, auditFile);
            BookingService bookingService = new BookingService(
                    bookingRepo, inventoryRepo, trainService, fareService,
                    seatAllocationService, waitlistService, auditFile);
            CancellationService cancellationService = new CancellationService(
                    bookingRepo, inventoryRepo, refundRepo, bookingService, waitlistService, auditFile);
            DisruptionService disruptionService = new DisruptionService(
                    delayRepo, refundRepo, bookingService, cancellationService, auditFile);
            ReportService reportService = new ReportService(refundRepo);

            seedInitialDataIfEmpty(accountService, trainService, routeRepo, trainRepo);

            ConsistencyChecker checker = new ConsistencyChecker(
                    dataDir, auditFile, backupManager,
                    userRepo, trainRepo, inventoryRepo, bookingRepo,
                    waitlistRepo, refundRepo, delayRepo,
                    bookingService, cancellationService, seatAllocationService, waitlistService);
            LinkedHashSet<String> issues = checker.reconcile();
            if (!issues.isEmpty()) {
                System.out.println("[STARTUP RECONCILIATION] Resolved/flagged " + issues.size() + " item(s):");
                for (String s : issues) System.out.println("  - " + s);
            }

            FileHelper.appendAudit(auditFile, "APP_START", "RailGuard started");

            Scanner scanner = new Scanner(System.in);
            PassengerMenu passengerMenu = new PassengerMenu(
                    scanner, accountService, trainService, bookingService,
                    cancellationService, fareService, waitlistService, disruptionService);
            AdminMenu adminMenu = new AdminMenu(scanner, trainService, reportService);

            runMainMenu(scanner, accountService, trainService, passengerMenu, adminMenu);

            backupManager.createSnapshot("clean_exit");
            FileHelper.appendAudit(auditFile, "APP_EXIT", "RailGuard exited cleanly");
            System.out.println("Backup snapshot saved. Goodbye!");
        } catch (RailGuardException e) {
            System.out.println("[FATAL STARTUP ERROR] " + e.getMessage());
        }
    }

    private static void runMainMenu(
            Scanner scanner, AccountService accountService, TrainService trainService,
            PassengerMenu passengerMenu, AdminMenu adminMenu) {
        while (true) {
            System.out.println("\n=====================================================");
            System.out.println("  RAILGUARD - Intelligent Railway Reservation System ");
            System.out.println("=====================================================");
            System.out.println(" 1. Passenger Registration");
            System.out.println(" 2. Passenger Login");
            System.out.println(" 3. Admin Login");
            System.out.println(" 4. Public Train Search");
            System.out.println(" 5. Exit");
            System.out.print("Select option: ");

            int choice = Validator.parseIntSafe(scanner.nextLine(), -1);
            try {
                switch (choice) {
                    case 1:
                        System.out.print("Full Name: ");
                        String name = scanner.nextLine();
                        System.out.print("Email: ");
                        String email = scanner.nextLine();
                        System.out.print("10-digit Phone: ");
                        String phone = scanner.nextLine();
                        System.out.print("Password: ");
                        String pass = scanner.nextLine();
                        System.out.print("Age: ");
                        int age = Validator.parseIntSafe(scanner.nextLine(), -1);
                        System.out.print("Gender (M/F/O): ");
                        String gender = scanner.nextLine();
                        System.out.print("Default Berth Preference (LB/MB/UB/SL/SU/NONE): ");
                        String pref = scanner.nextLine();
                        Passenger p = accountService.registerPassenger(name, email, phone, pass, age, gender, pref);
                        System.out.println("Registration successful! Your Passenger ID: " + p.getUserId());
                        break;
                    case 2:
                        System.out.print("Email: ");
                        String pEmail = scanner.nextLine();
                        System.out.print("Password: ");
                        String pPass = scanner.nextLine();
                        User u = accountService.login(pEmail, pPass);
                        if (!(u instanceof Passenger)) {
                            System.out.println("This account is an Admin account. Please use option 3.");
                        } else {
                            passengerMenu.show((Passenger) u);
                        }
                        break;
                    case 3:
                        System.out.print("Admin Email: ");
                        String aEmail = scanner.nextLine();
                        System.out.print("Admin Password: ");
                        String aPass = scanner.nextLine();
                        User au = accountService.login(aEmail, aPass);
                        if (!(au instanceof Admin)) {
                            System.out.println("Access denied: not an Admin account.");
                        } else {
                            adminMenu.show((Admin) au);
                        }
                        break;
                    case 4:
                        TreeSet<String> stations = trainService.getAllStations();
                        System.out.println("Stations: " + String.join(", ", stations));
                        System.out.print("From Station: ");
                        String from = scanner.nextLine().trim().toUpperCase();
                        System.out.print("To Station: ");
                        String to = scanner.nextLine().trim().toUpperCase();
                        List<Train> found = trainService.searchTrains(from, to);
                        if (found.isEmpty()) {
                            System.out.println("No trains found for " + from + " -> " + to);
                        } else {
                            String today = Validator.today();
                            int nowMin = Validator.minuteOfDay();
                            for (Train t : found) {
                                int depMin = Validator.parseTimeToMinutes(t.getDepartureTime());
                                String nextDate = nowMin < depMin ? today : Validator.addDays(today, 1);
                                System.out.printf(" %s | %-18s | Dep: %s Arr: %s | Date: %s | Classes: %s%n",
                                        t.getTrainNo(), t.getName(), t.getDepartureTime(), t.getArrivalTime(),
                                        nextDate, String.join(", ", t.getClassConfigs().keySet()));
                            }
                        }
                        break;
                    case 5:
                        return;
                    default:
                        System.out.println("Invalid choice. Please select 1-5.");
                }
            } catch (RailGuardException | InvalidInputException e) {
                System.out.println("[ERROR] " + e.getMessage());
            }
        }
    }

    private static void seedInitialDataIfEmpty(
            AccountService accountService, TrainService trainService,
            Repository<Route> routeRepo, Repository<Train> trainRepo) throws RailGuardException {
        accountService.ensureDefaultAdmin();

        if (routeRepo.findAll().isEmpty()) {
            trainService.saveRoute(Route.fromCsvRow(new String[] {
                "R1", "DEL:0|AMB:200|CHD:250|LDH:310|ASR:450"
            }));
            trainService.saveRoute(Route.fromCsvRow(new String[] {
                "R2", "DEL:0|JPR:300|UDZ:660|ADI:930|MUM:1380"
            }));
            trainService.saveRoute(Route.fromCsvRow(new String[] {
                "R3", "CHD:0|DEL:250|AGR:450|GWL:570|BPL:950"
            }));
            trainService.saveRoute(Route.fromCsvRow(new String[] {
                "R4", "ASR:0|LDH:140|CHD:200|AMB:250|DEL:450"
            }));
            trainService.saveRoute(Route.fromCsvRow(new String[] {
                "R5", "MUM:0|ADI:450|UDZ:720|JPR:1080|DEL:1380"
            }));
        }

        if (trainRepo.findAll().isEmpty()) {
            LinkedHashMap<String, String> c1 = new LinkedHashMap<>();
            c1.put("SL", "2x8@1.2/R2/W4");
            c1.put("3A", "1x8@2.4/R2/W3");
            c1.put("2A", "1x5@3.2/R2/W3");
            trainService.addTrain(new Train("12001", "Shatabdi Express", "R1", "07:15", "13:30",
                    Train.STATUS_ACTIVE, c1));

            LinkedHashMap<String, String> c2 = new LinkedHashMap<>();
            c2.put("SL", "3x8@1.1/R3/W5");
            c2.put("3A", "2x8@2.3/R2/W4");
            trainService.addTrain(new Train("12952", "Rajdhani Express", "R2", "16:30", "08:35",
                    Train.STATUS_ACTIVE, c2));

            LinkedHashMap<String, String> c3 = new LinkedHashMap<>();
            c3.put("SL", "2x8@1.0/R2/W4");
            c3.put("3A", "1x8@2.2/R2/W3");
            trainService.addTrain(new Train("12014", "Chandigarh Mail", "R3", "06:00", "19:45",
                    Train.STATUS_ACTIVE, c3));

            LinkedHashMap<String, String> c4 = new LinkedHashMap<>();
            c4.put("SL", "2x8@1.2/R2/W4");
            c4.put("3A", "1x8@2.4/R2/W3");
            c4.put("2A", "1x5@3.2/R2/W3");
            trainService.addTrain(new Train("12002", "Shatabdi Return", "R4", "15:00", "21:15",
                    Train.STATUS_ACTIVE, c4));

            LinkedHashMap<String, String> c5 = new LinkedHashMap<>();
            c5.put("SL", "3x8@1.1/R3/W5");
            c5.put("3A", "2x8@2.3/R2/W4");
            trainService.addTrain(new Train("12951", "Rajdhani Return", "R5", "17:00", "09:05",
                    Train.STATUS_ACTIVE, c5));
        }
    }
}
