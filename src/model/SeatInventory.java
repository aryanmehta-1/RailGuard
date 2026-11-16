package model;

import exception.InvalidInputException;
import java.util.TreeMap;
import util.Validator;

/**
 * Journey-specific 2D coach-seat inventory (Train + Journey Date + Travel Class).
 * Demonstrates 2D arrays (boolean[][]), intrinsic lock synchronization, and TreeMap reporting.
 */
public class SeatInventory {

    private final String trainNo;
    private final String journeyDate;
    private final String travelClass;
    private final int coaches;
    private final int seatsPerCoach;
    private final int racCapacity;
    private final int wlCapacity;
    private final boolean[][] seatMatrix;

    public SeatInventory(
            String trainNo,
            String journeyDate,
            String travelClass,
            int coaches,
            int seatsPerCoach,
            int racCapacity,
            int wlCapacity) {
        this.trainNo = Validator.requireNonEmpty(trainNo, "Train No").toUpperCase();
        this.journeyDate = Validator.requireValidDate(journeyDate, "Journey Date");
        this.travelClass = Validator.requireNonEmpty(travelClass, "Travel Class").toUpperCase();
        if (coaches <= 0 || seatsPerCoach <= 0 || racCapacity < 0 || wlCapacity < 0) {
            throw new InvalidInputException("Invalid inventory dimensions.");
        }
        this.coaches = coaches;
        this.seatsPerCoach = seatsPerCoach;
        this.racCapacity = racCapacity;
        this.wlCapacity = wlCapacity;
        this.seatMatrix = new boolean[coaches][seatsPerCoach];
    }

    public static String makeKey(String trainNo, String journeyDate, String travelClass) {
        return trainNo.trim().toUpperCase() + "|" + journeyDate.trim() + "|" + travelClass.trim().toUpperCase();
    }

    public String getKey() {
        return makeKey(trainNo, journeyDate, travelClass);
    }

    public String getTrainNo() { return trainNo; }
    public String getJourneyDate() { return journeyDate; }
    public String getTravelClass() { return travelClass; }
    public int getCoaches() { return coaches; }
    public int getSeatsPerCoach() { return seatsPerCoach; }
    public int getRacCapacity() { return racCapacity; }
    public int getWlCapacity() { return wlCapacity; }
    public int totalSeats() { return coaches * seatsPerCoach; }

    public synchronized boolean isOccupied(int coachIndex, int seatIndex) {
        checkBounds(coachIndex, seatIndex);
        return seatMatrix[coachIndex][seatIndex];
    }

    public synchronized boolean allocateSeat(int coachIndex, int seatIndex) {
        checkBounds(coachIndex, seatIndex);
        if (seatMatrix[coachIndex][seatIndex]) {
            return false;
        }
        seatMatrix[coachIndex][seatIndex] = true;
        return true;
    }

    public synchronized boolean releaseSeat(int coachIndex, int seatIndex) {
        checkBounds(coachIndex, seatIndex);
        boolean wasOccupied = seatMatrix[coachIndex][seatIndex];
        seatMatrix[coachIndex][seatIndex] = false;
        return wasOccupied;
    }

    public synchronized void clearAll() {
        for (int c = 0; c < coaches; c++) {
            for (int s = 0; s < seatsPerCoach; s++) {
                seatMatrix[c][s] = false;
            }
        }
    }

    public synchronized int countFree() {
        int free = 0;
        for (int c = 0; c < coaches; c++) {
            for (int s = 0; s < seatsPerCoach; s++) {
                if (!seatMatrix[c][s]) free++;
            }
        }
        return free;
    }

    public synchronized int countOccupied() {
        return totalSeats() - countFree();
    }

    public synchronized double getOccupancyRatio() {
        return totalSeats() == 0 ? 1.0 : (double) countOccupied() / totalSeats();
    }

    public synchronized TreeMap<Integer, Integer> freeSeatsPerCoach() {
        TreeMap<Integer, Integer> map = new TreeMap<>();
        for (int c = 0; c < coaches; c++) {
            int free = 0;
            for (int s = 0; s < seatsPerCoach; s++) {
                if (!seatMatrix[c][s]) free++;
            }
            map.put(c + 1, free);
        }
        return map;
    }

    public static String getBerthType(int oneBasedSeatNumber) {
        int mod = (oneBasedSeatNumber - 1) % 8;
        switch (mod) {
            case 0: case 3: return "LB";
            case 1: case 4: return "MB";
            case 2: case 5: return "UB";
            case 6: return "SL";
            default: return "SU";
        }
    }

    public static String formatCoachCode(String travelClass, int oneBasedCoach) {
        return travelClass.toUpperCase() + "-" + oneBasedCoach;
    }

    public static int parseCoachIndex(String coachCode) {
        if (coachCode == null || coachCode.isEmpty()) return -1;
        int dash = coachCode.lastIndexOf('-');
        if (dash < 0 || dash == coachCode.length() - 1) return -1;
        return Validator.parseIntSafe(coachCode.substring(dash + 1), -1) - 1;
    }

    private void checkBounds(int coachIndex, int seatIndex) {
        if (coachIndex < 0 || coachIndex >= coaches || seatIndex < 0 || seatIndex >= seatsPerCoach) {
            throw new InvalidInputException("Seat out of bounds: coach=" + coachIndex + ", seat=" + seatIndex);
        }
    }

    public synchronized String encodeMatrix() {
        StringBuilder sb = new StringBuilder(totalSeats() + coaches);
        for (int c = 0; c < coaches; c++) {
            if (c > 0) sb.append('|');
            for (int s = 0; s < seatsPerCoach; s++) {
                sb.append(seatMatrix[c][s] ? '1' : '0');
            }
        }
        return sb.toString();
    }

    public synchronized void decodeMatrix(String encoded) {
        String[] rows = encoded.split("\\|");
        if (rows.length != coaches) {
            throw new InvalidInputException("Matrix coach count mismatch.");
        }
        for (int c = 0; c < coaches; c++) {
            if (rows[c].length() != seatsPerCoach) {
                throw new InvalidInputException("Matrix seat count mismatch in coach " + (c + 1));
            }
            for (int s = 0; s < seatsPerCoach; s++) {
                char ch = rows[c].charAt(s);
                if (ch == '1') {
                    seatMatrix[c][s] = true;
                } else if (ch == '0') {
                    seatMatrix[c][s] = false;
                } else {
                    throw new InvalidInputException("Invalid matrix bit: " + ch);
                }
            }
        }
    }

    public synchronized String[] toCsvRow() {
        return new String[] {
            trainNo, journeyDate, travelClass,
            String.valueOf(coaches), String.valueOf(seatsPerCoach),
            String.valueOf(racCapacity), String.valueOf(wlCapacity),
            encodeMatrix()
        };
    }

    public static SeatInventory fromCsvRow(String[] r) {
        if (r == null || r.length != 8) {
            throw new InvalidInputException("Invalid inventory row.");
        }
        SeatInventory inv = new SeatInventory(
                r[0], r[1], r[2],
                Integer.parseInt(r[3].trim()),
                Integer.parseInt(r[4].trim()),
                Integer.parseInt(r[5].trim()),
                Integer.parseInt(r[6].trim()));
        inv.decodeMatrix(r[7]);
        return inv;
    }
}
