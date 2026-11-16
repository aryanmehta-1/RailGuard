package main;

import exception.InvalidInputException;
import exception.RailGuardException;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import java.util.TreeMap;
import java.util.TreeSet;
import model.Booking;
import model.DelayEvent;
import model.Passenger;
import model.Refund;
import model.Route;
import model.SeatInventory;
import model.Train;
import model.WaitlistEntry;
import service.AccountService;
import service.BookingOperations;
import service.CancellationOperations;
import service.DisruptionService;
import service.FareService;
import service.TrainOperations;
import service.WaitlistService;
import util.IdGenerator;
import util.Validator;

public class PassengerMenu {

    private final Scanner scanner;
    private final AccountService accountService;
    private final TrainOperations trainService;
    private final BookingOperations bookingService;
    private final CancellationOperations cancellationOps;
    private final FareService fareService;
    private final WaitlistService waitlistService;
    private final DisruptionService disruptionService;

    public PassengerMenu(
            Scanner scanner, AccountService accountService, TrainOperations trainService,
            BookingOperations bookingService, CancellationOperations cancellationOps,
            FareService fareService, WaitlistService waitlistService,
            DisruptionService disruptionService) {
        this.scanner = scanner;
        this.accountService = accountService;
        this.trainService = trainService;
        this.bookingService = bookingService;
        this.cancellationOps = cancellationOps;
        this.fareService = fareService;
        this.waitlistService = waitlistService;
        this.disruptionService = disruptionService;
    }

    public void show(Passenger passenger) {
        while (true) {
            System.out.println("\n================ PASSENGER MENU (" + passenger.getName() + ") ================");
            System.out.println(" 1. Search Trains");
            System.out.println(" 2. Check Seat Availability & Fare");
            System.out.println(" 3. Book Ticket");
            System.out.println(" 4. Cancel Ticket");
            System.out.println(" 5. View PNR Status");
            System.out.println(" 6. View Booking History & Refunds");
            System.out.println(" 7. Check Waiting-List Prediction");
            System.out.println(" 8. View Train Delay Status & Claim Compensation");
            System.out.println(" 9. View / Update Profile");
            System.out.println("10. Logout");
            System.out.print("Select option: ");

            int choice = Validator.parseIntSafe(scanner.nextLine(), -1);
            try {
                switch (choice) {
                    case 1: handleSearchTrains(); break;
                    case 2: handleCheckAvailability(); break;
                    case 3: handleBookTicket(passenger); break;
                    case 4: handleCancelTicket(passenger); break;
                    case 5: handlePnrStatus(); break;
                    case 6: handleBookingHistory(passenger); break;
                    case 7: handleWaitlistPrediction(); break;
                    case 8: handleDelayAndClaim(passenger); break;
                    case 9: handleProfile(passenger); break;
                    case 10:
                        System.out.println("Logged out successfully.");
                        return;
                    default:
                        System.out.println("Invalid option. Please choose 1-10.");
                }
            } catch (RailGuardException | InvalidInputException e) {
                System.out.println("[ERROR] " + e.getMessage());
            }
        }
    }

    private void handleSearchTrains() throws RailGuardException {
        TreeSet<String> stations = trainService.getAllStations();
        System.out.println("Available stations: " + String.join(", ", stations));
        System.out.print("From station: ");
        String from = scanner.nextLine().trim().toUpperCase();
        System.out.print("To station: ");
        String to = scanner.nextLine().trim().toUpperCase();

        List<Train> trains = trainService.searchTrains(from, to);
        if (trains.isEmpty()) {
            System.out.println("No active trains found between " + from + " and " + to + ".");
            return;
        }
        System.out.println("\n--- Matching Trains ---");
        String today = Validator.today();
        int nowMin = Validator.minuteOfDay();
        for (Train t : trains) {
            Route r = trainService.findRoute(t.getRouteId());
            int km = r.distanceBetween(from, to);
            int depMin = Validator.parseTimeToMinutes(t.getDepartureTime());
            String nextDate = nowMin < depMin ? today : Validator.addDays(today, 1);
            System.out.printf(" %s | %-18s | Dep: %s Arr: %s | Dist: %d km | Date: %s | Classes: %s%n",
                    t.getTrainNo(), t.getName(), t.getDepartureTime(), t.getArrivalTime(),
                    km, nextDate, String.join(", ", t.getClassConfigs().keySet()));
        }
    }

    private void handleCheckAvailability() throws RailGuardException {
        System.out.print("Train Number: ");
        String trainNo = scanner.nextLine().trim().toUpperCase();
        System.out.print("Journey Date (yyyyMMdd): ");
        String date = scanner.nextLine().trim();
        Validator.requireValidDate(date, "Journey Date");
        System.out.print("Travel Class (e.g., SL, 3A, 2A): ");
        String cls = scanner.nextLine().trim().toUpperCase();
        System.out.print("From station: ");
        String from = scanner.nextLine().trim().toUpperCase();
        System.out.print("To station: ");
        String to = scanner.nextLine().trim().toUpperCase();

        Train train = trainService.findTrain(trainNo);
        long daysAhead = Validator.daysBetween(Validator.today(), date);
        int depMin = Validator.parseTimeToMinutes(train.getDepartureTime());
        if (daysAhead < 0 || (daysAhead == 0 && Validator.minuteOfDay() >= depMin)) {
            throw new RailGuardException("TRAIN_DEPARTED",
                    "Train " + train.getTrainNo() + " has already departed for date " + date);
        }
        Route route = trainService.findRoute(train.getRouteId());
        int km = route.distanceBetween(from, to);
        SeatInventory inv = bookingService.getOrCreateInventory(trainNo, date, cls);

        int free = inv.countFree();
        int racUsed = waitlistService.countActive(inv.getKey(), WaitlistEntry.TYPE_RAC);
        int wlUsed = waitlistService.countActive(inv.getKey(), WaitlistEntry.TYPE_WL);
        double fare = fareService.calculateFare(km, train.getRatePerKm(cls), inv.getOccupancyRatio(), date);
        String breakdown = fareService.buildFareBreakdown(
                km, train.getRatePerKm(cls), inv.getOccupancyRatio(), date, Validator.today());

        System.out.println("\n--- Seat Availability & Live Fare ---");
        System.out.printf(" Train %s (%s) | Date: %s | Class: %s%n", train.getTrainNo(), train.getName(), date, cls);
        System.out.printf(" Confirmed Free: %d / %d | RAC Used: %d/%d | WL Used: %d/%d%n",
                free, inv.totalSeats(), racUsed, inv.getRacCapacity(), wlUsed, inv.getWlCapacity());
        TreeMap<Integer, Integer> perCoach = inv.freeSeatsPerCoach();
        System.out.print(" Free per Coach: ");
        for (Map.Entry<Integer, Integer> e : perCoach.entrySet()) {
            System.out.print(cls + "-" + e.getKey() + "=" + e.getValue() + "  ");
        }
        System.out.println();
        System.out.printf(" Dynamic Fare  : Rs. %.2f (%s)%n", fare, breakdown);
    }

    private void handleBookTicket(Passenger passenger) throws RailGuardException {
        System.out.print("Train Number: ");
        String trainNo = scanner.nextLine().trim().toUpperCase();
        System.out.print("Journey Date (yyyyMMdd): ");
        String date = scanner.nextLine().trim();
        System.out.print("Travel Class (e.g., SL, 3A): ");
        String cls = scanner.nextLine().trim().toUpperCase();
        System.out.print("From Station: ");
        String from = scanner.nextLine().trim().toUpperCase();
        System.out.print("To Station: ");
        String to = scanner.nextLine().trim().toUpperCase();
        System.out.print("Traveller Name (Enter for " + passenger.getName() + "): ");
        String tName = scanner.nextLine().trim();
        if (tName.isEmpty()) tName = passenger.getName();
        System.out.print("Traveller Age (Enter for " + passenger.getAge() + "): ");
        String ageRaw = scanner.nextLine().trim();
        int age = ageRaw.isEmpty() ? passenger.getAge() : Validator.parseIntSafe(ageRaw, -1);
        System.out.print("Gender M/F/O (Enter for " + passenger.getGender() + "): ");
        String gender = scanner.nextLine().trim();
        if (gender.isEmpty()) gender = passenger.getGender();
        System.out.print("Berth Preference LB/MB/UB/SL/SU/NONE (Enter for " + passenger.getPreferredBerth() + "): ");
        String pref = scanner.nextLine().trim();
        if (pref.isEmpty()) pref = passenger.getPreferredBerth();
        System.out.print("Optional Request ID for duplicate protection (Enter to auto-generate): ");
        String reqId = scanner.nextLine().trim();
        if (reqId.isEmpty()) reqId = IdGenerator.nextRequestId();

        Booking booking = bookingService.bookTicket(
                reqId, passenger, trainNo, date, cls, from, to, tName, age, gender, pref);
        System.out.println("\nBooking processed! Request ID: " + booking.getRequestId());
        System.out.println(booking.toTicketString());
    }

    private void handleCancelTicket(Passenger passenger) throws RailGuardException {
        System.out.print("Enter PNR to cancel: ");
        String pnr = scanner.nextLine().trim().toUpperCase();
        Refund refund = cancellationOps.cancelTicket(pnr, passenger.getUserId());
        System.out.printf("Ticket %s cancelled. Refund ID: %s | Amount: Rs. %.2f (%.1f%%)%n",
                pnr, refund.getRefundId(), refund.getAmount(), refund.getPercent());
    }

    private void handlePnrStatus() throws RailGuardException {
        System.out.print("Enter PNR: ");
        String pnr = scanner.nextLine().trim().toUpperCase();
        Booking b = bookingService.getBookingByPnr(pnr);
        System.out.println(b.toTicketString());
        if (Booking.STATUS_RAC.equals(b.getStatus()) || Booking.STATUS_WAITING.equals(b.getStatus())) {
            WaitlistEntry entry = waitlistService.findActiveEntryByPnr(b.getPnr());
            if (entry != null) {
                System.out.println("Current Queue Position: " + entry.getType() + " #" + entry.getPosition());
            }
        }
    }

    private void handleBookingHistory(Passenger passenger) {
        List<Booking> history = bookingService.getBookingHistory(passenger.getUserId());
        if (history.isEmpty()) {
            System.out.println("No bookings found.");
        } else {
            System.out.println("\n--- Your Bookings (Most Recent First) ---");
            for (Booking b : history) {
                System.out.printf(" %s | Train %s | %s | %s->%s | %s | Seat: %s-%d | Rs. %.2f%n",
                        b.getPnr(), b.getTrainNo(), b.getJourneyDate(), b.getFromStation(), b.getToStation(),
                        b.getStatus(), b.getCoach().isEmpty() ? "-" : b.getCoach(), b.getSeatNumber(), b.getFare());
            }
        }
        List<Refund> refunds = cancellationOps.getRefundHistory(passenger.getUserId());
        if (!refunds.isEmpty()) {
            System.out.println("\n--- Your Refund History ---");
            for (Refund r : refunds) {
                System.out.printf(" %s | PNR: %s | %s | Rs. %.2f | %s | %s%n",
                        r.getRefundId(), r.getPnr(), r.getType(), r.getAmount(), r.getStatus(), r.getReason());
            }
        }
    }

    private void handleWaitlistPrediction() throws RailGuardException {
        System.out.print("Enter Waiting-List PNR: ");
        String pnr = scanner.nextLine().trim().toUpperCase();
        Booking b = bookingService.getBookingByPnr(pnr);
        SeatInventory inv = bookingService.getOrCreateInventory(
                b.getTrainNo(), b.getJourneyDate(), b.getTravelClass());
        System.out.println(waitlistService.estimateConfirmation(b, inv, Validator.today()));
    }

    private void handleDelayAndClaim(Passenger passenger) throws RailGuardException {
        System.out.print("Enter Train Number (or Enter for all delays): ");
        String trainNo = scanner.nextLine().trim().toUpperCase();
        List<DelayEvent> delays = trainNo.isEmpty()
                ? disruptionService.getAllDelays()
                : disruptionService.getDelaysForTrain(trainNo, "");
        if (delays.isEmpty()) {
            System.out.println("No train delays recorded.");
            return;
        }
        System.out.println("\n--- Recorded Train Delays ---");
        for (DelayEvent d : delays) {
            System.out.printf(" %s | Train %s | Date %s | Delay: %d min | New ETA: %s | Comp: %.0f%% | Reason: %s%n",
                    d.getDelayId(), d.getTrainNo(), d.getJourneyDate(), d.getDelayMinutes(),
                    d.getNewArrivalTime(), d.getEligiblePercent(), d.getReason());
        }
        System.out.print("Claim delay compensation? (Y/N): ");
        if ("Y".equalsIgnoreCase(scanner.nextLine().trim())) {
            System.out.print("Enter your PNR: ");
            String pnr = scanner.nextLine().trim().toUpperCase();
            System.out.print("Enter Delay ID: ");
            String delayId = scanner.nextLine().trim().toUpperCase();
            Refund refund = disruptionService.claimDelayCompensation(pnr, passenger.getUserId(), delayId);
            System.out.printf("Delay compensation approved! Refund %s: Rs. %.2f (%.0f%%)%n",
                    refund.getRefundId(), refund.getAmount(), refund.getPercent());
        }
    }

    private void handleProfile(Passenger passenger) throws RailGuardException {
        System.out.println(passenger.displayProfile());
        System.out.print("Update profile? (Y/N): ");
        if ("Y".equalsIgnoreCase(scanner.nextLine().trim())) {
            System.out.print("New Name (Enter to keep): ");
            String name = scanner.nextLine();
            System.out.print("New Phone (Enter to keep): ");
            String phone = scanner.nextLine();
            System.out.print("New Age (Enter to keep): ");
            int age = Validator.parseIntSafe(scanner.nextLine(), 0);
            System.out.print("New Default Berth Pref LB/MB/UB/SL/SU/NONE (Enter to keep): ");
            String pref = scanner.nextLine();
            accountService.updatePassengerProfile(passenger, name, phone, age, pref);
            System.out.println("Profile updated: " + passenger.displayProfile());
        }
    }
}
