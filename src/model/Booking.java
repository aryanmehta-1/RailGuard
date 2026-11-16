package model;

import exception.InvalidInputException;
import util.Validator;

/**
 * Ticket booking record (source of truth for passenger reservations).
 * Demonstrates constructor chaining (this(...)), String.intern() pooling,
 * StringBuilder and String.format ticket rendering.
 */
public class Booking {

    public static final String STATUS_CONFIRMED = "CONFIRMED";
    public static final String STATUS_RAC = "RAC";
    public static final String STATUS_WAITING = "WAITING";
    public static final String STATUS_CANCELLED = "CANCELLED";
    public static final String STATUS_NO_SHOW = "NO_SHOW";
    public static final String STATUS_COMPLETED = "COMPLETED";

    public static final String PHASE_NONE = "";
    public static final String PHASE_PRE_DEPARTURE = "PRE_DEPARTURE";
    public static final String PHASE_POST_DEPARTURE = "POST_DEPARTURE";

    private final String pnr;
    private final String requestId;
    private final String passengerId;
    private final String trainNo;
    private final String journeyDate;
    private final String travelClass;
    private final String fromStation;
    private final String toStation;
    private final String travellerName;
    private final int age;
    private final String gender;
    private final String berthPreference;
    private String status;
    private String coach;
    private int seatNumber;
    private String berthType;
    private double fare;
    private String fareBreakdown;
    private final long bookedAt;
    private long cancelledAt;
    private boolean boarded;
    private String noShowPhase;

    public Booking(
            String pnr, String requestId, String passengerId,
            String trainNo, String journeyDate, String travelClass,
            String fromStation, String toStation,
            String travellerName, int age, String gender, String berthPreference,
            double fare, String fareBreakdown, long bookedAt) {
        this(pnr, requestId, passengerId, trainNo, journeyDate, travelClass,
                fromStation, toStation, travellerName, age, gender, berthPreference,
                STATUS_WAITING, "", 0, "", fare, fareBreakdown, bookedAt, 0L, false, PHASE_NONE);
    }

    public Booking(
            String pnr, String requestId, String passengerId,
            String trainNo, String journeyDate, String travelClass,
            String fromStation, String toStation,
            String travellerName, int age, String gender, String berthPreference,
            String status, String coach, int seatNumber, String berthType,
            double fare, String fareBreakdown, long bookedAt, long cancelledAt,
            boolean boarded, String noShowPhase) {
        this.pnr = Validator.requireNonEmpty(pnr, "PNR");
        this.requestId = Validator.requireNonEmpty(requestId, "Request ID");
        this.passengerId = Validator.requireNonEmpty(passengerId, "Passenger ID");
        this.trainNo = Validator.requireNonEmpty(trainNo, "Train No").toUpperCase();
        this.journeyDate = Validator.requireValidDate(journeyDate, "Journey Date");
        this.travelClass = Validator.requireNonEmpty(travelClass, "Travel Class").toUpperCase().intern();
        this.fromStation = Validator.requireNonEmpty(fromStation, "From Station").toUpperCase();
        this.toStation = Validator.requireNonEmpty(toStation, "To Station").toUpperCase();
        this.travellerName = Validator.requireNonEmpty(travellerName, "Traveller Name");
        this.age = Validator.validateAge(age);
        this.gender = Validator.validateGender(gender);
        this.berthPreference = Validator.validateBerthPreference(berthPreference);
        this.status = Validator.requireNonEmpty(status, "Status").toUpperCase().intern();
        this.coach = coach == null ? "" : coach.trim();
        this.seatNumber = seatNumber;
        this.berthType = (berthType == null ? "" : berthType.trim().toUpperCase()).intern();
        if (fare < 0) {
            throw new InvalidInputException("Fare cannot be negative.");
        }
        this.fare = fare;
        this.fareBreakdown = fareBreakdown == null ? "" : fareBreakdown;
        this.bookedAt = bookedAt;
        this.cancelledAt = cancelledAt;
        this.boarded = boarded;
        this.noShowPhase = noShowPhase == null ? PHASE_NONE : noShowPhase.trim().toUpperCase();
    }

    public String getInventoryKey() {
        return SeatInventory.makeKey(trainNo, journeyDate, travelClass);
    }

    public String getPnr() { return pnr; }
    public String getRequestId() { return requestId; }
    public String getPassengerId() { return passengerId; }
    public String getTrainNo() { return trainNo; }
    public String getJourneyDate() { return journeyDate; }
    public String getTravelClass() { return travelClass; }
    public String getFromStation() { return fromStation; }
    public String getToStation() { return toStation; }
    public String getTravellerName() { return travellerName; }
    public int getAge() { return age; }
    public String getGender() { return gender; }
    public String getBerthPreference() { return berthPreference; }
    public String getStatus() { return status; }
    public String getCoach() { return coach; }
    public int getSeatNumber() { return seatNumber; }
    public String getBerthType() { return berthType; }
    public double getFare() { return fare; }
    public String getFareBreakdown() { return fareBreakdown; }
    public long getBookedAt() { return bookedAt; }
    public long getCancelledAt() { return cancelledAt; }
    public boolean isBoarded() { return boarded; }
    public String getNoShowPhase() { return noShowPhase; }

    public void setStatus(String status) { this.status = status.trim().toUpperCase().intern(); }
    public void setSeatAssignment(String coach, int seatNumber, String berthType) {
        this.coach = coach == null ? "" : coach;
        this.seatNumber = seatNumber;
        this.berthType = (berthType == null ? "" : berthType.trim().toUpperCase()).intern();
    }
    public void clearSeatAssignment() {
        this.coach = "";
        this.seatNumber = 0;
        this.berthType = "".intern();
    }
    public void setCancelledAt(long cancelledAt) { this.cancelledAt = cancelledAt; }
    public void setBoarded(boolean boarded) { this.boarded = boarded; }
    public void setNoShowPhase(String noShowPhase) {
        this.noShowPhase = noShowPhase == null ? PHASE_NONE : noShowPhase.trim().toUpperCase();
    }

    public String toTicketString() {
        StringBuilder sb = new StringBuilder();
        sb.append("====================================================\n");
        sb.append("              RAILGUARD E-TICKET (SIM)              \n");
        sb.append("====================================================\n");
        sb.append(String.format(" PNR        : %-16s  Status : %s%n", pnr, status));
        sb.append(String.format(" Train      : %-16s  Class  : %s%n", trainNo, travelClass));
        sb.append(String.format(" Journey    : %s -> %s  Date   : %s%n", fromStation, toStation, journeyDate));
        sb.append(String.format(" Traveller  : %s (%d/%s)  Pref: %s%n", travellerName, age, gender, berthPreference));
        if (STATUS_CONFIRMED.equals(status) && !coach.isEmpty() && seatNumber > 0) {
            sb.append(String.format(" Seat       : Coach %s, Seat %d (%s)%n", coach, seatNumber, berthType));
        } else {
            sb.append(String.format(" Seat       : Not assigned (%s)%n", status));
        }
        sb.append(String.format(" Fare       : Rs. %.2f%n", fare));
        sb.append(String.format(" Breakdown  : %s%n", fareBreakdown));
        sb.append(String.format(" Boarded    : %s%s%n",
                boarded ? "YES" : "NO",
                noShowPhase.isEmpty() ? "" : " | No-Show Phase: " + noShowPhase));
        sb.append("====================================================");
        return sb.toString();
    }

    public String[] toCsvRow() {
        return new String[] {
            pnr, requestId, passengerId, trainNo, journeyDate, travelClass,
            fromStation, toStation, travellerName, String.valueOf(age), gender, berthPreference,
            status, coach, String.valueOf(seatNumber), berthType,
            String.format("%.2f", fare), fareBreakdown,
            String.valueOf(bookedAt), String.valueOf(cancelledAt),
            boarded ? "Y" : "N", noShowPhase
        };
    }

    public static Booking fromCsvRow(String[] r) {
        if (r == null || r.length != 22) {
            throw new InvalidInputException("Invalid booking row length.");
        }
        return new Booking(
                r[0], r[1], r[2], r[3], r[4], r[5].intern(),
                r[6], r[7], r[8], Integer.parseInt(r[9].trim()), r[10], r[11],
                r[12].intern(), r[13], Integer.parseInt(r[14].trim()), r[15].intern(),
                Double.parseDouble(r[16].trim()), r[17],
                Long.parseLong(r[18].trim()), Long.parseLong(r[19].trim()),
                "Y".equalsIgnoreCase(r[20].trim()), r[21]);
    }
}
