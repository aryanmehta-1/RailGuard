package util;

/**
 * Thread-safe static ID generator for RailGuard entities.
 * Re-seeded from persisted records at startup by ConsistencyChecker.
 */
public class IdGenerator {

    private static long userSeq = 1000;
    private static long pnrSeq = 100000;
    private static long entrySeq = 1000;
    private static long refundSeq = 1000;
    private static long delaySeq = 1000;
    private static long requestSeq = 1000;

    private IdGenerator() {
    }

    public static synchronized String nextUserId(String prefix) {
        userSeq++;
        return prefix + userSeq;
    }

    public static synchronized String nextPnr() {
        pnrSeq++;
        return "PNR" + pnrSeq;
    }

    public static synchronized String nextEntryId() {
        entrySeq++;
        return "WL" + entrySeq;
    }

    public static synchronized String nextRefundId() {
        refundSeq++;
        return "RF" + refundSeq;
    }

    public static synchronized String nextDelayId() {
        delaySeq++;
        return "DL" + delaySeq;
    }

    public static synchronized String nextRequestId() {
        requestSeq++;
        return "REQ" + requestSeq;
    }

    public static synchronized void observeUserId(String id) {
        long n = extractTrailingNumber(id);
        if (n > userSeq) userSeq = n;
    }

    public static synchronized void observePnr(String pnr) {
        long n = extractTrailingNumber(pnr);
        if (n > pnrSeq) pnrSeq = n;
    }

    public static synchronized void observeEntryId(String id) {
        long n = extractTrailingNumber(id);
        if (n > entrySeq) entrySeq = n;
    }

    public static synchronized void observeRefundId(String id) {
        long n = extractTrailingNumber(id);
        if (n > refundSeq) refundSeq = n;
    }

    public static synchronized void observeDelayId(String id) {
        long n = extractTrailingNumber(id);
        if (n > delaySeq) delaySeq = n;
    }

    public static synchronized void observeRequestId(String id) {
        long n = extractTrailingNumber(id);
        if (n > requestSeq) requestSeq = n;
    }

    private static long extractTrailingNumber(String id) {
        if (id == null) return 0;
        int i = id.length() - 1;
        while (i >= 0 && Character.isDigit(id.charAt(i))) {
            i--;
        }
        if (i == id.length() - 1) return 0;
        try {
            return Long.parseLong(id.substring(i + 1));
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
