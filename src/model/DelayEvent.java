package model;

import exception.InvalidInputException;
import util.Validator;

/**
 * Recorded train delay event for a specific train and journey date.
 */
public class DelayEvent {

    private final String delayId;
    private final String trainNo;
    private final String journeyDate;
    private final int delayMinutes;
    private final String reason;
    private final String newArrivalTime;
    private final long recordedAt;
    private final double eligiblePercent;

    public DelayEvent(
            String delayId, String trainNo, String journeyDate,
            int delayMinutes, String reason, String newArrivalTime,
            long recordedAt, double eligiblePercent) {
        this.delayId = Validator.requireNonEmpty(delayId, "Delay ID");
        this.trainNo = Validator.requireNonEmpty(trainNo, "Train No").toUpperCase();
        this.journeyDate = Validator.requireValidDate(journeyDate, "Journey Date");
        if (delayMinutes < 0) {
            throw new InvalidInputException("Delay minutes cannot be negative.");
        }
        this.delayMinutes = delayMinutes;
        this.reason = Validator.requireNonEmpty(reason, "Delay Reason");
        Validator.parseTimeToMinutes(newArrivalTime);
        this.newArrivalTime = newArrivalTime;
        this.recordedAt = recordedAt;
        this.eligiblePercent = eligiblePercent;
    }

    public String getDelayId() { return delayId; }
    public String getTrainNo() { return trainNo; }
    public String getJourneyDate() { return journeyDate; }
    public int getDelayMinutes() { return delayMinutes; }
    public String getReason() { return reason; }
    public String getNewArrivalTime() { return newArrivalTime; }
    public long getRecordedAt() { return recordedAt; }
    public double getEligiblePercent() { return eligiblePercent; }

    public String[] toCsvRow() {
        return new String[] {
            delayId, trainNo, journeyDate, String.valueOf(delayMinutes),
            reason, newArrivalTime, String.valueOf(recordedAt),
            String.format("%.1f", eligiblePercent)
        };
    }

    public static DelayEvent fromCsvRow(String[] r) {
        if (r == null || r.length != 8) {
            throw new InvalidInputException("Invalid delay row.");
        }
        return new DelayEvent(
                r[0], r[1], r[2],
                Integer.parseInt(r[3].trim()), r[4], r[5],
                Long.parseLong(r[6].trim()),
                Double.parseDouble(r[7].trim()));
    }
}
