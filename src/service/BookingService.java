package service;

import exception.RailGuardException;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import model.Booking;
import model.Passenger;
import model.SeatInventory;
import model.Train;
import util.FileHelper;
import util.Validator;

/**
 * Handles seat allocation, booking, RAC/WL promotion, cancellation, and refund reports.
 */
public class BookingService {

    private final File invFile = new File("data/inventory.csv");
    private final File bookFile = new File("data/bookings.csv");
    private final File refFile = new File("data/refunds.csv");
    private final TrainOperations trainService;
    private final Map<String, SeatInventory> inventories = new LinkedHashMap<>();
    private final Map<String, Booking> bookings = new LinkedHashMap<>();
    private final List<String[]> refunds = new ArrayList<>();
    private long pnrSeq = 100000, refSeq = 1000, reqSeq = 1000;

    public BookingService(TrainOperations trainService) throws RailGuardException {
        this.trainService = trainService;
        for (String[] r : FileHelper.readRecords(invFile, "inventory", 8)) {
            SeatInventory inv = SeatInventory.fromCsvRow(r);
            inventories.put(inv.getKey(), inv);
        }
        for (String[] r : FileHelper.readRecords(bookFile, "bookings", 22)) {
            Booking b = Booking.fromCsvRow(r);
            bookings.put(b.getPnr(), b);
            pnrSeq = Math.max(pnrSeq, FileHelper.extractNumber(b.getPnr()));
            reqSeq = Math.max(reqSeq, FileHelper.extractNumber(b.getRequestId()));
        }
        for (String[] r : FileHelper.readRecords(refFile, "refunds", 9)) {
            refunds.add(r);
            refSeq = Math.max(refSeq, FileHelper.extractNumber(r[0]));
        }
    }

    public String nextRequestId() { return "REQ" + (++reqSeq); }

    public SeatInventory getOrCreateInventory(String trainNo, String date, String cls) throws RailGuardException {
        Validator.requireValidDate(date, "Journey Date");
        Train t = trainService.findTrain(trainNo);
        String c = Validator.requireNonEmpty(cls, "Travel Class").toUpperCase();
        String key = SeatInventory.makeKey(t.getTrainNo(), date, c);
        SeatInventory inv = inventories.get(key);
        if (inv == null) {
            inv = new SeatInventory(t.getTrainNo(), date, c, t.getCoaches(c),
                    t.getSeatsPerCoach(c), t.getRacCapacity(c), t.getWlCapacity(c));
            inventories.put(key, inv);
            saveInventories();
        }
        return inv;
    }

    public int countActiveQueue(String invKey, String status) {
        int count = 0;
        for (Booking b : bookings.values()) if (b.getInventoryKey().equals(invKey) && status.equals(b.getStatus())) count++;
        return count;
    }

    public int getQueuePosition(Booking target) {
        int pos = 1;
        for (Booking b : bookings.values()) {
            if (b.getInventoryKey().equals(target.getInventoryKey()) && b.getStatus().equals(target.getStatus())
                    && b.getBookedAt() < target.getBookedAt()) pos++;
        }
        return pos;
    }

    private String[] allocateBestSeat(SeatInventory inv, String pref, int age) {
        int bestScore = -1, bestC = -1, bestS = -1;
        for (int c = 0; c < inv.getCoaches(); c++) {
            for (int s = 0; s < inv.getSeatsPerCoach(); s++) {
                if (inv.isOccupied(c, s)) continue;
                String berth = SeatInventory.getBerthType(s + 1);
                int score = (!"NONE".equals(pref) && berth.equals(pref)) ? 100 : 0;
                if (age >= 60 && ("LB".equals(berth) || "SL".equals(berth))) score += "LB".equals(berth) ? 60 : 50;
                if (score > bestScore) { bestScore = score; bestC = c; bestS = s; }
            }
        }
        if (bestC < 0) return null;
        inv.setOccupied(bestC, bestS, true);
        int seatNo = bestS + 1;
        return new String[] { SeatInventory.formatCoachCode(inv.getTravelClass(), bestC + 1),
                String.valueOf(seatNo), SeatInventory.getBerthType(seatNo) };
    }

    public Booking bookTicket(String reqId, Passenger p, String trainNo, String date, String cls,
                              String from, String to, String name, int age, String gender, String pref)
            throws RailGuardException {
        for (Booking b : bookings.values()) if (b.getRequestId().equals(reqId)) return b;
        Train train = trainService.findTrain(trainNo);
        long daysAhead = Validator.daysBetween(Validator.today(), Validator.requireValidDate(date, "Journey Date"));
        if (daysAhead < 0 || (daysAhead == 0 && Validator.minuteOfDay() >= Validator.parseTimeToMinutes(train.getDepartureTime()))) {
            throw new RailGuardException("Train " + train.getTrainNo() + " has already departed for " + date);
        }
        int km = trainService.findRoute(train.getRouteId()).distanceBetween(from, to);
        String c = cls.trim().toUpperCase();
        SeatInventory inv = getOrCreateInventory(train.getTrainNo(), date, c);

        double fare = trainService.calculateFare(km, train.getRatePerKm(c), inv.getOccupancyRatio(), date);
        String breakdown = trainService.buildFareBreakdown(km, train.getRatePerKm(c), inv.getOccupancyRatio(), date);
        String pnr = "PNR" + (++pnrSeq), status, coach = "", berthType = "";
        int seatNo = 0;

        if (inv.countFree() > 0) {
            String[] seat = allocateBestSeat(inv, Validator.validateBerthPreference(pref), age);
            status = Booking.STATUS_CONFIRMED;
            coach = seat[0]; seatNo = Integer.parseInt(seat[1]); berthType = seat[2];
        } else if (countActiveQueue(inv.getKey(), Booking.STATUS_RAC) < train.getRacCapacity(c)) {
            status = Booking.STATUS_RAC;
        } else if (countActiveQueue(inv.getKey(), Booking.STATUS_WAITING) < train.getWlCapacity(c)) {
            status = Booking.STATUS_WAITING;
        } else {
            throw new RailGuardException("No Confirmed, RAC, or Waiting-List capacity left.");
        }

        Booking b = new Booking(pnr, reqId, p.getUserId(), train.getTrainNo(), date, c, from, to,
                name, age, gender, pref, status, coach, seatNo, berthType, fare, breakdown, System.currentTimeMillis(), 0L);
        bookings.put(pnr, b);
        saveBookings();
        saveInventories();
        FileHelper.appendAudit("BOOKING_CREATED", pnr + " status=" + status);
        return b;
    }

    public String[] cancelTicket(String pnr, String passengerId) throws RailGuardException {
        Booking b = getBookingByPnr(pnr);
        if (!b.getPassengerId().equals(passengerId)) throw new RailGuardException("You can only cancel your own booking.");
        if (Booking.STATUS_CANCELLED.equals(b.getStatus())) throw new RailGuardException("Ticket already cancelled.");

        boolean wasConfirmed = Booking.STATUS_CONFIRMED.equals(b.getStatus());
        int coachIdx = SeatInventory.parseCoachIndex(b.getCoach()), seatIdx = b.getSeatNumber() - 1;
        long days = Validator.daysBetween(Validator.today(), b.getJourneyDate());
        double amt = (Booking.STATUS_RAC.equals(b.getStatus()) || Booking.STATUS_WAITING.equals(b.getStatus()))
                ? Math.max(0.0, Math.round(b.getFare() - 15.0))
                : Math.round(b.getFare() * (days >= 2 ? 0.90 : (days == 1 ? 0.75 : 0.50)));
        double pct = b.getFare() > 0 ? (amt * 100.0 / b.getFare()) : 0.0;

        b.setStatus(Booking.STATUS_CANCELLED);
        b.setCancelledAt(System.currentTimeMillis());
        b.clearSeatAssignment();

        String[] refRow = { "RF" + (++refSeq), b.getPnr(), "CANCELLATION", String.format("%.2f", amt),
                String.format("%.1f", pct), "PROCESSED", String.valueOf(System.currentTimeMillis()), "", "Passenger cancellation" };
        refunds.add(refRow);

        if (wasConfirmed && coachIdx >= 0 && seatIdx >= 0) {
            SeatInventory inv = getOrCreateInventory(b.getTrainNo(), b.getJourneyDate(), b.getTravelClass());
            inv.setOccupied(coachIdx, seatIdx, false);
            Booking nextRac = findEarliest(inv.getKey(), Booking.STATUS_RAC);
            Booking nextWl = findEarliest(inv.getKey(), Booking.STATUS_WAITING);
            Booking promote = nextRac != null ? nextRac : nextWl;
            if (promote != null && inv.countFree() > 0) {
                String[] seat = allocateBestSeat(inv, promote.getBerthPreference(), promote.getAge());
                promote.setStatus(Booking.STATUS_CONFIRMED);
                promote.setSeatAssignment(seat[0], Integer.parseInt(seat[1]), seat[2]);
                if (nextRac != null && nextWl != null) nextWl.setStatus(Booking.STATUS_RAC);
            }
            saveInventories();
        }
        saveBookings();
        FileHelper.writeRecords(refFile, "refunds", 9, refunds);
        return refRow;
    }

    private Booking findEarliest(String invKey, String status) {
        Booking earliest = null;
        for (Booking b : bookings.values()) {
            if (b.getInventoryKey().equals(invKey) && status.equals(b.getStatus())
                    && (earliest == null || b.getBookedAt() < earliest.getBookedAt())) earliest = b;
        }
        return earliest;
    }

    public Booking getBookingByPnr(String pnr) throws RailGuardException {
        Booking b = pnr == null ? null : bookings.get(pnr.trim().toUpperCase());
        if (b == null) throw new RailGuardException("No booking found for PNR: " + pnr);
        return b;
    }

    public List<Booking> getBookingHistory(String passengerId) {
        List<Booking> list = new ArrayList<>();
        for (Booking b : bookings.values()) if (b.getPassengerId().equals(passengerId)) list.add(b);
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

    public String buildRefundReport(String filter) {
        StringBuilder sb = new StringBuilder("---------------- REFUND REPORT ----------------\n");
        int shown = 0;
        for (String[] r : refunds) {
            if (filter.isEmpty() || r[2].equalsIgnoreCase(filter)) {
                sb.append(String.format(" %s | PNR: %-10s | %-12s | Rs. %7s (%s%%) | %s | %s%n",
                        r[0], r[1], r[2], r[3], r[4], r[5], r[8]));
                shown++;
            }
        }
        if (shown == 0) sb.append(" No refund records found.\n");
        return sb.append("-----------------------------------------------").toString();
    }

    public String estimateWaitlist(Booking b) throws RailGuardException {
        if (!Booking.STATUS_WAITING.equals(b.getStatus())) return "Ticket " + b.getPnr() + " is " + b.getStatus() + " (not WAITING).";
        int pos = getQueuePosition(b), total = 0, cancelled = 0;
        for (Booking bk : bookings.values()) {
            if (bk.getTrainNo().equals(b.getTrainNo()) && bk.getTravelClass().equals(b.getTravelClass())) {
                total++;
                if (Booking.STATUS_CANCELLED.equals(bk.getStatus())) cancelled++;
            }
        }
        long daysLeft = Validator.daysBetween(Validator.today(), b.getJourneyDate());
        double expected = (total == 0 ? 0.15 : (double) cancelled / total) * Math.max(total, 5) * (daysLeft >= 7 ? 1.0 : 0.5);
        String cat = expected >= pos ? "HIGH" : (expected >= 0.5 * pos ? "MODERATE" : "LOW");
        return String.format("WL Estimate for %s | Position: WL#%d | Days Left: %d | Category: %s (Estimate only)",
                b.getPnr(), pos, daysLeft, cat);
    }

    private void saveInventories() throws RailGuardException {
        List<String[]> rows = new ArrayList<>();
        for (SeatInventory i : inventories.values()) rows.add(i.toCsvRow());
        FileHelper.writeRecords(invFile, "inventory", 8, rows);
    }

    private void saveBookings() throws RailGuardException {
        List<String[]> rows = new ArrayList<>();
        for (Booking b : bookings.values()) rows.add(b.toCsvRow());
        FileHelper.writeRecords(bookFile, "bookings", 22, rows);
    }
}