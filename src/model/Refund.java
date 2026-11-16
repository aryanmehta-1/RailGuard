package model;

import exception.InvalidInputException;
import util.Validator;

/**
 * Cancellation or Delay compensation refund record.
 * Uniqueness key: pnr|type|delayId prevents duplicate refunds.
 */
public class Refund {

    public static final String TYPE_CANCELLATION = "CANCELLATION";
    public static final String TYPE_DELAY = "DELAY";

    public static final String STATUS_PROCESSED = "PROCESSED";
    public static final String STATUS_VOID_DUPLICATE = "VOID_DUPLICATE";

    private final String refundId;
    private final String pnr;
    private final String type;
    private final double amount;
    private final double percent;
    private String status;
    private final long processedAt;
    private final String delayId;
    private final String reason;

    public Refund(
            String refundId, String pnr, String type, double amount,
            double percent, String status, long processedAt,
            String delayId, String reason) {
        this.refundId = Validator.requireNonEmpty(refundId, "Refund ID");
        this.pnr = Validator.requireNonEmpty(pnr, "PNR");
        this.type = Validator.requireNonEmpty(type, "Refund Type").toUpperCase();
        if (amount < 0) {
            throw new InvalidInputException("Refund amount cannot be negative.");
        }
        this.amount = amount;
        this.percent = percent;
        this.status = Validator.requireNonEmpty(status, "Refund Status").toUpperCase();
        this.processedAt = processedAt;
        this.delayId = delayId == null ? "" : delayId.trim();
        this.reason = reason == null ? "" : reason.trim();
    }

    public static String makeUniqueKey(String pnr, String type, String delayId) {
        return pnr.trim() + "|" + type.trim().toUpperCase() + "|" + (delayId == null ? "" : delayId.trim());
    }

    public String getUniqueKey() {
        return makeUniqueKey(pnr, type, delayId);
    }

    public String getRefundId() { return refundId; }
    public String getPnr() { return pnr; }
    public String getType() { return type; }
    public double getAmount() { return amount; }
    public double getPercent() { return percent; }
    public String getStatus() { return status; }
    public long getProcessedAt() { return processedAt; }
    public String getDelayId() { return delayId; }
    public String getReason() { return reason; }

    public void setStatus(String status) { this.status = status.trim().toUpperCase(); }

    public String[] toCsvRow() {
        return new String[] {
            refundId, pnr, type, String.format("%.2f", amount),
            String.format("%.1f", percent), status,
            String.valueOf(processedAt), delayId, reason
        };
    }

    public static Refund fromCsvRow(String[] r) {
        if (r == null || r.length != 9) {
            throw new InvalidInputException("Invalid refund row.");
        }
        return new Refund(
                r[0], r[1], r[2],
                Double.parseDouble(r[3].trim()),
                Double.parseDouble(r[4].trim()),
                r[5], Long.parseLong(r[6].trim()), r[7], r[8]);
    }
}
