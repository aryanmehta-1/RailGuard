package model;

import exception.RailGuardException;
import java.util.TreeMap;
import util.Validator;

/**
 * 2D coach-seat matrix (boolean[][]) and berth-type inventory per train, date, and class.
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

    public SeatInventory(String trainNo, String journeyDate, String travelClass,
                         int coaches, int seatsPerCoach, int racCapacity, int wlCapacity)
            throws RailGuardException {
        this.trainNo = Validator.requireNonEmpty(trainNo, "Train No").toUpperCase();
        this.journeyDate = Validator.requireValidDate(journeyDate, "Journey Date");
        this.travelClass = Validator.requireNonEmpty(travelClass, "Travel Class").toUpperCase();
        if (coaches <= 0 || seatsPerCoach <= 0) throw new RailGuardException("Invalid inventory size.");
        this.coaches = coaches;
        this.seatsPerCoach = seatsPerCoach;
        this.racCapacity = racCapacity;
        this.wlCapacity = wlCapacity;
        this.seatMatrix = new boolean[coaches][seatsPerCoach];
    }

    public static String makeKey(String trainNo, String date, String cls) {
        return trainNo.trim().toUpperCase() + "|" + date.trim() + "|" + cls.trim().toUpperCase();
    }

    public String getKey() { return makeKey(trainNo, journeyDate, travelClass); }
    public String getTravelClass() { return travelClass; }
    public int getCoaches() { return coaches; }
    public int getSeatsPerCoach() { return seatsPerCoach; }
    public int getRacCapacity() { return racCapacity; }
    public int getWlCapacity() { return wlCapacity; }
    public int totalSeats() { return coaches * seatsPerCoach; }

    public boolean isOccupied(int c, int s) { return seatMatrix[c][s]; }
    public void setOccupied(int c, int s, boolean occupied) { seatMatrix[c][s] = occupied; }

    public int countFree() {
        int free = 0;
        for (int c = 0; c < coaches; c++) {
            for (int s = 0; s < seatsPerCoach; s++) if (!seatMatrix[c][s]) free++;
        }
        return free;
    }

    public double getOccupancyRatio() {
        return totalSeats() == 0 ? 1.0 : (double) (totalSeats() - countFree()) / totalSeats();
    }

    public TreeMap<Integer, Integer> freeSeatsPerCoach() {
        TreeMap<Integer, Integer> map = new TreeMap<>();
        for (int c = 0; c < coaches; c++) {
            int free = 0;
            for (int s = 0; s < seatsPerCoach; s++) if (!seatMatrix[c][s]) free++;
            map.put(c + 1, free);
        }
        return map;
    }

    public static String getBerthType(int oneBasedSeatNo) {
        int mod = (oneBasedSeatNo - 1) % 8;
        if (mod == 0 || mod == 3) return "LB";
        if (mod == 1 || mod == 4) return "MB";
        if (mod == 2 || mod == 5) return "UB";
        return mod == 6 ? "SL" : "SU";
    }

    public static String formatCoachCode(String cls, int oneBasedCoach) {
        return cls.toUpperCase() + "-" + oneBasedCoach;
    }

    public static int parseCoachIndex(String coachCode) {
        if (coachCode == null || !coachCode.contains("-")) return -1;
        return Validator.parseIntSafe(coachCode.substring(coachCode.lastIndexOf('-') + 1), -1) - 1;
    }

    public String encodeMatrix() {
        StringBuilder sb = new StringBuilder();
        for (int c = 0; c < coaches; c++) {
            if (c > 0) sb.append('|');
            for (int s = 0; s < seatsPerCoach; s++) sb.append(seatMatrix[c][s] ? '1' : '0');
        }
        return sb.toString();
    }

    public String[] toCsvRow() {
        return new String[] {
            trainNo, journeyDate, travelClass, String.valueOf(coaches),
            String.valueOf(seatsPerCoach), String.valueOf(racCapacity),
            String.valueOf(wlCapacity), encodeMatrix()
        };
    }

    public static SeatInventory fromCsvRow(String[] r) throws RailGuardException {
        if (r == null || r.length != 8) throw new RailGuardException("Invalid inventory row.");
        SeatInventory inv = new SeatInventory(r[0], r[1], r[2], Integer.parseInt(r[3].trim()),
                Integer.parseInt(r[4].trim()), Integer.parseInt(r[5].trim()), Integer.parseInt(r[6].trim()));
        String[] rows = r[7].split("\\|");
        for (int c = 0; c < inv.coaches && c < rows.length; c++) {
            for (int s = 0; s < inv.seatsPerCoach && s < rows[c].length(); s++) {
                inv.seatMatrix[c][s] = rows[c].charAt(s) == '1';
            }
        }
        return inv;
    }
}