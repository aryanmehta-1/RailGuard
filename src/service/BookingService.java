package service;

import exception.RailGuardException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import model.Booking;
import model.Passenger;
import model.SeatInventory;
import model.Train;
import util.DatabaseHelper;
import util.Validator;

/**
 * Core booking engine: seat allocation, booking, RAC/WL promotion, cancellation, and refund reports.
 */
public class BookingService {

    private final TrainOperations trainService;
    private final Map<String, SeatInventory> inventories = new LinkedHashMap<>();
    private final Map<String, Booking> bookings = new LinkedHashMap<>();
    private final List<String[]> refunds = new ArrayList<>();

    private long pnrSeq = 100000;
    private long refSeq = 1000;

    public BookingService(TrainOperations trainService) throws RailGuardException {
        this.trainService = trainService;

        for (SeatInventory inv : DatabaseHelper.loadInventories()) {
            inventories.put(inv.getKey(), inv);
        }
        for (Booking b : DatabaseHelper.loadBookings()) {
            bookings.put(b.getPnr(), b);
            pnrSeq = Math.max(pnrSeq, Validator.extractNumber(b.getPnr()));
        }
        for (String[] row : DatabaseHelper.loadRefunds()) {
            refunds.add(row);
            refSeq = Math.max(refSeq, Validator.extractNumber(row[0]));
        }
    }

    public SeatInventory getOrCreateInventory(String trainNo, String date, String cls) throws RailGuardException {
        Validator.requireValidDate(date, "Journey Date");
        Train t = trainService.findTrain(trainNo);
        String travelClass = Validator.requireNonEmpty(cls, "Travel Class").toUpperCase();
        String key = SeatInventory.makeKey(t.getTrainNo(), date, travelClass);

        SeatInventory inv = inventories.get(key);
        if (inv == null) {
            inv = new SeatInventory(
                    t.getTrainNo(), date, travelClass,
                    t.getCoaches(travelClass), t.getSeatsPerCoach(travelClass),
                    t.getRacCapacity(travelClass), t.getWlCapacity(travelClass));
            inventories.put(key, inv);
            DatabaseHelper.saveInventory(inv);
        }
        return inv;
    }

    public int countActiveQueue(String invKey, String status) {
        int count = 0;
        for (Booking b : bookings.values()) {
            if (b.getInventoryKey().equals(invKey) && status.equals(b.getStatus())) count++;
        }
        return count;
    }

    public int getQueuePosition(Booking target) {
        int pos = 1;
        for (Booking b : bookings.values()) {
            if (b.getInventoryKey().equals(target.getInventoryKey())
                    && b.getStatus().equals(target.getStatus())
                    && b.getBookedAt() < target.getBookedAt()) {
                pos++;
            }
        }
        return pos;
    }

    // Finds the free seat with the highest score based on berth preference and senior citizen age (60+)
    private String[] allocateBestSeat(SeatInventory inv, String pref, int age) {
        int bestScore = -1, bestCoach = -1, bestSeat = -1;

        for (int c = 0; c < inv.getCoaches(); c++) {
            for (int s = 0; s < inv.getSeatsPerCoach(); s++) {
                if (inv.isOccupied(c, s)) continue;
                String berth = SeatInventory.getBerthType(s + 1);
                int score = 0;
                if (!"NONE".equals(pref) && berth.equals(pref)) score += 100;
                if (age >= 60 && ("LB".equals(berth) || "SL".equals(berth))) {
                    score += "LB".equals(berth) ? 60 : 50;
                }
                if (score > bestScore) {
                    bestScore = score;
                    bestCoach = c;
                    bestSeat = s;
                }
            }
        }

        if (bestCoach < 0) return null;
        inv.setOccupied(bestCoach, bestSeat, true);
        int seatNo = bestSeat + 1;
        return new String[] {
            SeatInventory.formatCoachCode(inv.getTravelClass(), bestCoach + 1),
            String.valueOf(seatNo),
            SeatInventory.getBerthType(seatNo)
        };
    }

    public void ensureNotDeparted(Train train, String date) throws RailGuardException {
        Validator.requireValidDate(date, "Journey Date");
        long daysAhead = Validator.daysBetween(Validator.today(), date);
        int depMin = Validator.parseTimeToMinutes(train.getDepartureTime());
        if (daysAhead < 0 || (daysAhead == 0 && Validator.minuteOfDay() >= depMin)) {
            throw new RailGuardException("Train " + train.getTrainNo() + " has already departed for " + date);
        }
    }

    // Synchronized so multiple threads cannot book the same seat at the same time
    public synchronized Booking bookTicket(
            Passenger p, String trainNo, String date, String cls,
            String from, String to, String name, int age, String gender, String pref)
            throws RailGuardException {

        Train train = trainService.findTrain(trainNo);
        ensureNotDeparted(train, date);

        int km = trainService.findRoute(train.getRouteId()).distanceBetween(from, to);
        String travelClass = cls.trim().toUpperCase();
        SeatInventory inv = getOrCreateInventory(train.getTrainNo(), date, travelClass);

        double rate = train.getRatePerKm(travelClass);
        double occ = inv.getOccupancyRatio();
        double fare = trainService.calculateFare(km, rate, occ, date);
        String breakdown = trainService.buildFareBreakdown(km, rate, occ, date);

        String pnr = "PNR" + (++pnrSeq);
        String status, coach = "", berthType = "";
        int seatNo = 0;

        // Priority: 1. Confirmed Seat -> 2. RAC -> 3. Waiting List
        if (inv.countFree() > 0) {
            String[] seat = allocateBestSeat(inv, Validator.validateBerthPreference(pref), age);
            status = Booking.STATUS_CONFIRMED;
            coach = seat[0];
            seatNo = Integer.parseInt(seat[1]);
            berthType = seat[2];
        } else if (countActiveQueue(inv.getKey(), Booking.STATUS_RAC) < train.getRacCapacity(travelClass)) {
            status = Booking.STATUS_RAC;
        } else if (countActiveQueue(inv.getKey(), Booking.STATUS_WAITING) < train.getWlCapacity(travelClass)) {
            status = Booking.STATUS_WAITING;
        } else {
            throw new RailGuardException("No Confirmed, RAC, or Waiting-List capacity left.");
        }

        Booking b = new Booking(
                pnr, p.getUserId(), train.getTrainNo(), date, travelClass,
                from, to, name, age, gender, pref, status, coach, seatNo, berthType,
                fare, breakdown, System.currentTimeMillis());

        bookings.put(pnr, b);
        DatabaseHelper.saveBooking(b);
        DatabaseHelper.saveInventory(inv);
        return b;
    }

    // Used by BookingSimulation to demonstrate thread-safe concurrent booking
    public synchronized String bookDemoSeatSynchronized(SeatInventory demoInv, String passengerName) {
        String[] seat = allocateBestSeat(demoInv, "LB", 30);
        if (seat != null) return "CONFIRMED (Seat " + seat[0] + "-" + seat[1] + " " + seat[2] + ")";
        return "RAC (All confirmed seats taken)";
    }

    public synchronized String[] cancelTicket(String pnr, String passengerId) throws RailGuardException {
        Booking b = getBookingByPnr(pnr);
        if (!b.getPassengerId().equals(passengerId)) throw new RailGuardException("You can only cancel your own booking.");
        if (Booking.STATUS_CANCELLED.equals(b.getStatus())) throw new RailGuardException("Ticket already cancelled.");

        boolean wasConfirmed = Booking.STATUS_CONFIRMED.equals(b.getStatus());
        int coachIdx = SeatInventory.parseCoachIndex(b.getCoach());
        int seatIdx = b.getSeatNumber() - 1;

        double amt = calculateRefundAmount(b);
        double pct = b.getFare() > 0 ? (amt * 100.0 / b.getFare()) : 0.0;

        b.setStatus(Booking.STATUS_CANCELLED);
        b.clearSeatAssignment();

        String refundId = "RF" + (++refSeq);
        String[] refRow = { refundId, b.getPnr(), String.format("%.2f", amt), String.format("%.1f", pct), "Passenger cancellation" };
        refunds.add(refRow);

        DatabaseHelper.cancelBookingWithTransaction(b, refundId, amt, pct, "Passenger cancellation");
        if (wasConfirmed && coachIdx >= 0 && seatIdx >= 0) {
            releaseAndPromote(b, coachIdx, seatIdx);
        }
        return refRow;
    }

    private double calculateRefundAmount(Booking b) throws RailGuardException {
        if (Booking.STATUS_RAC.equals(b.getStatus()) || Booking.STATUS_WAITING.equals(b.getStatus())) {
            return Math.max(0.0, Math.round(b.getFare() - 15.0));
        }
        long days = Validator.daysBetween(Validator.today(), b.getJourneyDate());
        double ratio = 0.50;
        if (days >= 2) ratio = 0.90;
        else if (days == 1) ratio = 0.75;
        return Math.round(b.getFare() * ratio);
    }

    private void releaseAndPromote(Booking cancelled, int coachIdx, int seatIdx) throws RailGuardException {
        SeatInventory inv = getOrCreateInventory(
                cancelled.getTrainNo(), cancelled.getJourneyDate(), cancelled.getTravelClass());
        inv.setOccupied(coachIdx, seatIdx, false);

        Booking nextRac = findEarliest(inv.getKey(), Booking.STATUS_RAC);
        Booking nextWl = findEarliest(inv.getKey(), Booking.STATUS_WAITING);
        Booking toConfirm = (nextRac != null) ? nextRac : nextWl;

        if (toConfirm != null && inv.countFree() > 0) {
            String[] seat = allocateBestSeat(inv, toConfirm.getBerthPreference(), toConfirm.getAge());
            toConfirm.setStatus(Booking.STATUS_CONFIRMED);
            toConfirm.setSeatAssignment(seat[0], Integer.parseInt(seat[1]), seat[2]);
            DatabaseHelper.saveBooking(toConfirm);

            if (nextRac != null && nextWl != null) {
                nextWl.setStatus(Booking.STATUS_RAC);
                DatabaseHelper.saveBooking(nextWl);
            }
        }
        DatabaseHelper.saveInventory(inv);
    }

    private Booking findEarliest(String invKey, String status) {
        Booking earliest = null;
        for (Booking b : bookings.values()) {
            if (b.getInventoryKey().equals(invKey) && status.equals(b.getStatus())) {
                if (earliest == null || b.getBookedAt() < earliest.getBookedAt()) earliest = b;
            }
        }
        return earliest;
    }

    public Booking getBookingByPnr(String pnr) throws RailGuardException {
        Booking b = (pnr == null) ? null : bookings.get(pnr.trim().toUpperCase());
        if (b == null) throw new RailGuardException("No booking found for PNR: " + pnr);
        return b;
    }

    public List<Booking> getBookingHistory(String passengerId) {
        List<Booking> list = new ArrayList<>();
        for (Booking b : bookings.values()) {
            if (b.getPassengerId().equals(passengerId)) list.add(b);
        }
        list.sort(Comparator.comparingLong(Booking::getBookedAt).reversed());
        return list;
    }

    public List<String[]> getRefundHistory(String passengerId) {
        List<String[]> list = new ArrayList<>();
        for (String[] r : refunds) {
            Booking b = bookings.get(r[1]);
            if (b != null && b.getPassengerId().equals(passengerId)) list.add(r);
        }
        return list;
    }

    public String buildRefundReport() {
        StringBuilder sb = new StringBuilder("---------------- REFUND REPORT ----------------\n");
        if (refunds.isEmpty()) {
            sb.append(" No refund records found.\n");
        } else {
            for (String[] r : refunds) {
                sb.append(String.format(" %s | PNR: %-10s | Rs. %7s (%s%%) | %s%n",
                        r[0], r[1], r[2], r[3], r[4]));
            }
        }
        sb.append("-----------------------------------------------");
        return sb.toString();
    }
}
