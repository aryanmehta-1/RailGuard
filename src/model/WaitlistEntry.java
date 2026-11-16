package model;

import exception.InvalidInputException;
import util.Validator;

/**
 * RAC or Waiting-List queue entry linked to a Booking PNR.
 * Natural ordering: RAC before WL, then earliest joinedAt, then entryId.
 */
public class WaitlistEntry implements Comparable<WaitlistEntry> {

    public static final String TYPE_RAC = "RAC";
    public static final String TYPE_WL = "WL";

    public static final String STATE_ACTIVE = "ACTIVE";
    public static final String STATE_PROMOTED = "PROMOTED";
    public static final String STATE_CANCELLED = "CANCELLED";

    private final String entryId;
    private final String pnr;
    private final String trainNo;
    private final String journeyDate;
    private final String travelClass;
    private String type;
    private int position;
    private String state;
    private final long joinedAt;
    private long promotedAt;

    public WaitlistEntry(
            String entryId, String pnr, String trainNo, String journeyDate,
            String travelClass, String type, int position, String state,
            long joinedAt, long promotedAt) {
        this.entryId = Validator.requireNonEmpty(entryId, "Entry ID");
        this.pnr = Validator.requireNonEmpty(pnr, "PNR");
        this.trainNo = Validator.requireNonEmpty(trainNo, "Train No").toUpperCase();
        this.journeyDate = Validator.requireValidDate(journeyDate, "Journey Date");
        this.travelClass = Validator.requireNonEmpty(travelClass, "Travel Class").toUpperCase();
        String t = Validator.requireNonEmpty(type, "Queue Type").toUpperCase();
        if (!TYPE_RAC.equals(t) && !TYPE_WL.equals(t)) {
            throw new InvalidInputException("Waitlist type must be RAC or WL.");
        }
        this.type = t;
        this.position = position;
        String s = Validator.requireNonEmpty(state, "State").toUpperCase();
        if (!STATE_ACTIVE.equals(s) && !STATE_PROMOTED.equals(s) && !STATE_CANCELLED.equals(s)) {
            throw new InvalidInputException("Invalid waitlist state: " + s);
        }
        this.state = s;
        this.joinedAt = joinedAt;
        this.promotedAt = promotedAt;
    }

    public String getInventoryKey() {
        return SeatInventory.makeKey(trainNo, journeyDate, travelClass);
    }

    public String getEntryId() { return entryId; }
    public String getPnr() { return pnr; }
    public String getTrainNo() { return trainNo; }
    public String getJourneyDate() { return journeyDate; }
    public String getTravelClass() { return travelClass; }
    public String getType() { return type; }
    public int getPosition() { return position; }
    public String getState() { return state; }
    public long getJoinedAt() { return joinedAt; }
    public long getPromotedAt() { return promotedAt; }

    public void setType(String type) { this.type = type.trim().toUpperCase(); }
    public void setPosition(int position) { this.position = position; }
    public void setState(String state) { this.state = state.trim().toUpperCase(); }
    public void setPromotedAt(long promotedAt) { this.promotedAt = promotedAt; }

    @Override
    public int compareTo(WaitlistEntry other) {
        int t1 = TYPE_RAC.equals(this.type) ? 0 : 1;
        int t2 = TYPE_RAC.equals(other.type) ? 0 : 1;
        if (t1 != t2) return Integer.compare(t1, t2);
        int timeCmp = Long.compare(this.joinedAt, other.joinedAt);
        if (timeCmp != 0) return timeCmp;
        return this.entryId.compareTo(other.entryId);
    }

    public String[] toCsvRow() {
        return new String[] {
            entryId, pnr, trainNo, journeyDate, travelClass,
            type, String.valueOf(position), state,
            String.valueOf(joinedAt), String.valueOf(promotedAt)
        };
    }

    public static WaitlistEntry fromCsvRow(String[] r) {
        if (r == null || r.length != 10) {
            throw new InvalidInputException("Invalid waitlist row.");
        }
        return new WaitlistEntry(
                r[0], r[1], r[2], r[3], r[4], r[5],
                Integer.parseInt(r[6].trim()), r[7],
                Long.parseLong(r[8].trim()), Long.parseLong(r[9].trim()));
    }
}
