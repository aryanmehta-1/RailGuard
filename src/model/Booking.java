package model;

import exception.RailGuardException;
import util.Validator;

/**
 * Ticket booking record (PNR, status, coach/seat, fare) and formatted E-Ticket renderer.
 */
public class Booking {

    public static final String STATUS_CONFIRMED = "CONFIRMED";
    public static final String STATUS_RAC = "RAC";
    public static final String STATUS_WAITING = "WAITING";
    public static final String STATUS_CANCELLED = "CANCELLED";

    private final String pnr;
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
    private final double fare;
    private final String fareBreakdown;
    private final long bookedAt;

    private String status;
    private String coach;
    private int seatNumber;
    private String berthType;

    public Booking(String pnr, String passengerId, String trainNo, String journeyDate,
                   String travelClass, String fromStation, String toStation, String travellerName,
                   int age, String gender, String berthPreference, String status, String coach,
                   int seatNumber, String berthType, double fare, String fareBreakdown, long bookedAt)
            throws RailGuardException {
        this.pnr = Validator.requireNonEmpty(pnr, "PNR");
        this.passengerId = Validator.requireNonEmpty(passengerId, "Passenger ID");
        this.trainNo = Validator.requireNonEmpty(trainNo, "Train No").toUpperCase();
        this.journeyDate = Validator.requireValidDate(journeyDate, "Journey Date");
        this.travelClass = Validator.requireNonEmpty(travelClass, "Travel Class").toUpperCase();
        this.fromStation = Validator.requireNonEmpty(fromStation, "From Station").toUpperCase();
        this.toStation = Validator.requireNonEmpty(toStation, "To Station").toUpperCase();
        this.travellerName = Validator.requireNonEmpty(travellerName, "Traveller Name");
        this.age = Validator.validateAge(age);
        this.gender = Validator.validateGender(gender);
        this.berthPreference = Validator.validateBerthPreference(berthPreference);
        this.status = Validator.requireNonEmpty(status, "Status").toUpperCase();
        this.coach = (coach == null) ? "" : coach.trim();
        this.seatNumber = seatNumber;
        this.berthType = (berthType == null) ? "" : berthType.trim().toUpperCase();
        this.fare = fare;
        this.fareBreakdown = (fareBreakdown == null) ? "" : fareBreakdown;
        this.bookedAt = bookedAt;
    }

    public String getInventoryKey() { return SeatInventory.makeKey(trainNo, journeyDate, travelClass); }
    public String getPnr() { return pnr; }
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

    public void setStatus(String status) { this.status = status.trim().toUpperCase(); }

    public void setSeatAssignment(String coach, int seatNumber, String berthType) {
        this.coach = coach;
        this.seatNumber = seatNumber;
        this.berthType = berthType;
    }

    public void clearSeatAssignment() {
        this.coach = "";
        this.seatNumber = 0;
        this.berthType = "";
    }

    public String toTicketString() {
        String seatInfo = "Not assigned (" + status + ")";
        if (STATUS_CONFIRMED.equals(status) && seatNumber > 0) {
            seatInfo = "Coach " + coach + ", Seat " + seatNumber + " (" + berthType + ")";
        }
        return String.format(
                "====================================================%n"
                + "              RAILGUARD E-TICKET (SIM)              %n"
                + "====================================================%n"
                + " PNR        : %-16s  Status : %s%n"
                + " Train      : %-16s  Class  : %s%n"
                + " Journey    : %s -> %s  Date   : %s%n"
                + " Traveller  : %s (%d/%s)  Pref: %s%n"
                + " Seat       : %s%n"
                + " Fare       : Rs. %.2f%n"
                + " Breakdown  : %s%n"
                + "====================================================",
                pnr, status, trainNo, travelClass, fromStation, toStation, journeyDate,
                travellerName, age, gender, berthPreference, seatInfo, fare, fareBreakdown);
    }
}
