package main;

import exception.RailGuardException;
import java.util.List;
import java.util.Map;
import java.util.Scanner;
import model.Booking;
import model.Passenger;
import model.SeatInventory;
import model.Train;
import service.BookingService;
import service.TrainOperations;
import util.Validator;

/**
 * Console menu for logged-in passengers (search, availability, booking, cancellation, PNR, and profile).
 */
public class PassengerMenu {

    private final Scanner sc;
    private final TrainOperations trainService;
    private final BookingService bookingService;

    public PassengerMenu(Scanner sc, TrainOperations trainService, BookingService bookingService) {
        this.sc = sc;
        this.trainService = trainService;
        this.bookingService = bookingService;
    }

    public void show(Passenger p) {
        while (true) {
            System.out.println("\n================ PASSENGER MENU (" + p.getName() + ") ================");
            System.out.println(" 1. Search Trains");
            System.out.println(" 2. Check Seat Availability & Fare");
            System.out.println(" 3. Book Ticket");
            System.out.println(" 4. Cancel Ticket");
            System.out.println(" 5. View PNR Status");
            System.out.println(" 6. View Booking History & Refunds");
            System.out.println(" 7. View / Update Profile");
            System.out.println(" 8. Logout");
            System.out.print("Select option: ");

            int choice = Validator.parseIntSafe(sc.nextLine(), -1);
            try {
                switch (choice) {
                    case 1: searchTrains(); break;
                    case 2: checkAvailability(); break;
                    case 3: bookTicket(p); break;
                    case 4: cancelTicket(p); break;
                    case 5: viewPnrStatus(); break;
                    case 6: viewHistory(p); break;
                    case 7: updateProfile(p); break;
                    case 8:
                        System.out.println("Logged out successfully.");
                        return;
                    default:
                        System.out.println("Invalid option. Please choose 1-8.");
                }
            } catch (RailGuardException e) {
                System.out.println("[ERROR] " + e.getMessage());
            }
        }
    }

    private String askUpper(String label) {
        System.out.print(label);
        return sc.nextLine().trim().toUpperCase();
    }

    private void searchTrains() throws RailGuardException {
        System.out.println("Available stations: " + String.join(", ", trainService.getAllStations()));
        String from = askUpper("From station: ");
        String to = askUpper("To station: ");

        List<Train> trains = trainService.searchTrains(from, to);
        if (trains.isEmpty()) {
            System.out.println("No active trains found.");
            return;
        }

        String today = Validator.today();
        int nowMin = Validator.minuteOfDay();
        for (Train t : trains) {
            int km = trainService.findRoute(t.getRouteId()).distanceBetween(from, to);
            int depMin = Validator.parseTimeToMinutes(t.getDepartureTime());
            String nextDate = (nowMin < depMin) ? today : Validator.addDays(today, 1);

            System.out.printf(" %s | %-18s | Dep: %s Arr: %s | Dist: %d km | Date: %s | Classes: %s%n",
                    t.getTrainNo(), t.getName(), t.getDepartureTime(), t.getArrivalTime(),
                    km, nextDate, String.join(", ", t.getClassConfigs().keySet()));
        }
    }

    private void checkAvailability() throws RailGuardException {
        String trainNo = askUpper("Train Number: ");
        System.out.print("Journey Date (yyyyMMdd): ");
        String date = Validator.requireValidDate(sc.nextLine().trim(), "Date");
        String cls = askUpper("Travel Class (SL, 3A, 2A): ");
        String from = askUpper("From station: ");
        String to = askUpper("To station: ");

        Train train = trainService.findTrain(trainNo);
        bookingService.ensureNotDeparted(train, date);
        int km = trainService.findRoute(train.getRouteId()).distanceBetween(from, to);
        SeatInventory inv = bookingService.getOrCreateInventory(trainNo, date, cls);

        int racUsed = bookingService.countActiveQueue(inv.getKey(), Booking.STATUS_RAC);
        int wlUsed = bookingService.countActiveQueue(inv.getKey(), Booking.STATUS_WAITING);
        double fare = trainService.calculateFare(km, train.getRatePerKm(cls), inv.getOccupancyRatio(), date);
        String breakdown = trainService.buildFareBreakdown(km, train.getRatePerKm(cls), inv.getOccupancyRatio(), date);

        System.out.println("\n--- Seat Availability & Live Fare ---");
        System.out.printf(" Train %s (%s) | Date: %s | Class: %s%n",
                train.getTrainNo(), train.getName(), date, cls);
        System.out.printf(" Confirmed Free: %d / %d | RAC Used: %d/%d | WL Used: %d/%d%n",
                inv.countFree(), inv.totalSeats(), racUsed, inv.getRacCapacity(), wlUsed, inv.getWlCapacity());

        System.out.print(" Free per Coach: ");
        for (Map.Entry<Integer, Integer> e : inv.freeSeatsPerCoach().entrySet()) {
            System.out.print(cls + "-" + e.getKey() + "=" + e.getValue() + "  ");
        }
        System.out.printf("%n Dynamic Fare  : Rs. %.2f (%s)%n", fare, breakdown);
    }

    private void bookTicket(Passenger p) throws RailGuardException {
        String trainNo = askUpper("Train Number: ");
<<<<<<< Updated upstream
        System.out.print("Journey Date (yyyyMMdd): "); String date = sc.nextLine().trim();
        String cls = askUpper("Travel Class (SL, 3A, 2A): "), from = askUpper("From Station: "), to = askUpper("To Station: ");
        System.out.print("Traveller Name (Enter for " + p.getName() + "): "); String name = sc.nextLine().trim();
=======
        System.out.print("Journey Date (yyyyMMdd): ");
        String date = sc.nextLine().trim();
        String cls = askUpper("Travel Class (SL, 3A): ");
        String from = askUpper("From Station: ");
        String to = askUpper("To Station: ");

        System.out.print("Traveller Name (Enter for " + p.getName() + "): ");
        String name = sc.nextLine().trim();
>>>>>>> Stashed changes
        if (name.isEmpty()) name = p.getName();

        System.out.print("Traveller Age (Enter for " + p.getAge() + "): ");
        String ageRaw = sc.nextLine().trim();
        int age = ageRaw.isEmpty() ? p.getAge() : Validator.parseIntSafe(ageRaw, -1);

        System.out.print("Gender M/F/O (Enter for " + p.getGender() + "): ");
        String gender = sc.nextLine().trim();
        if (gender.isEmpty()) gender = p.getGender();

        System.out.print("Berth Pref LB/MB/UB/SL/SU/NONE (Enter for " + p.getPreferredBerth() + "): ");
        String pref = sc.nextLine().trim();
        if (pref.isEmpty()) pref = p.getPreferredBerth();

        Booking b = bookingService.bookTicket(p, trainNo, date, cls, from, to, name, age, gender, pref);
        System.out.println("\n" + b.toTicketString());
    }

    private void cancelTicket(Passenger p) throws RailGuardException {
        String pnr = askUpper("Enter PNR to cancel: ");
        String[] ref = bookingService.cancelTicket(pnr, p.getUserId());
        System.out.printf("Ticket %s cancelled. Refund ID: %s | Amount: Rs. %s (%s%%)%n",
                ref[1], ref[0], ref[2], ref[3]);
    }

    private void viewPnrStatus() throws RailGuardException {
        Booking b = bookingService.getBookingByPnr(askUpper("Enter PNR: "));
        System.out.println(b.toTicketString());
        if (Booking.STATUS_RAC.equals(b.getStatus()) || Booking.STATUS_WAITING.equals(b.getStatus())) {
            System.out.println("Current Queue Position: " + b.getStatus() + " #" + bookingService.getQueuePosition(b));
        }
    }

    private void viewHistory(Passenger p) {
        List<Booking> history = bookingService.getBookingHistory(p.getUserId());
        if (history.isEmpty()) {
            System.out.println("No bookings found.");
        } else {
            System.out.println("\n--- Your Bookings ---");
            for (Booking b : history) {
                String seat = (b.getSeatNumber() > 0) ? (b.getCoach() + "-" + b.getSeatNumber()) : "-";
                System.out.printf(" %s | Train %s | %s | %s->%s | %s | Seat: %s | Rs. %.2f%n",
                        b.getPnr(), b.getTrainNo(), b.getJourneyDate(), b.getFromStation(), b.getToStation(),
                        b.getStatus(), seat, b.getFare());
            }
        }

        List<String[]> refunds = bookingService.getRefundHistory(p.getUserId());
        if (!refunds.isEmpty()) {
            System.out.println("\n--- Your Refund History ---");
            for (String[] r : refunds) {
                System.out.printf(" %s | PNR: %s | Rs. %s | %s%n", r[0], r[1], r[2], r[4]);
            }
        }
    }

    private void updateProfile(Passenger p) throws RailGuardException {
        System.out.println(p.displayProfile());
        System.out.print("Update profile? (Y/N): ");
<<<<<<< Updated upstream
        if ("Y".equalsIgnoreCase(sc.nextLine().trim())) {
            System.out.print("New Name (Enter to keep): "); String name = sc.nextLine().trim();
            if (!name.isEmpty()) p.setName(name);
            System.out.print("New Phone (Enter to keep): "); String phone = sc.nextLine().trim();
            if (!phone.isEmpty()) p.setPhone(phone);
            System.out.print("New Age (Enter to keep): "); int age = Validator.parseIntSafe(sc.nextLine(), 0);
            if (age > 0) p.setAge(age);
            System.out.print("New Berth Pref LB/MB/UB/SL/SU/NONE (Enter to keep): "); String pref = sc.nextLine().trim();
            if (!pref.isEmpty()) p.setPreferredBerth(pref);
            RailGuardApplication.saveUsers();
            System.out.println("Profile updated: " + p.displayProfile());
=======
        if (!"Y".equalsIgnoreCase(sc.nextLine().trim())) {
            return;
>>>>>>> Stashed changes
        }
        System.out.print("New Name (Enter to keep): ");
        String name = sc.nextLine().trim();
        if (!name.isEmpty()) p.setName(name);

        System.out.print("New Phone (Enter to keep): ");
        String phone = sc.nextLine().trim();
        if (!phone.isEmpty()) p.setPhone(phone);

        System.out.print("New Age (Enter to keep): ");
        int age = Validator.parseIntSafe(sc.nextLine(), 0);
        if (age > 0) p.setAge(age);

        System.out.print("New Berth Pref (Enter to keep): ");
        String pref = sc.nextLine().trim();
        if (!pref.isEmpty()) p.setPreferredBerth(pref);

        RailGuardApplication.saveUsers();
        System.out.println("Profile updated: " + p.displayProfile());
    }
}
