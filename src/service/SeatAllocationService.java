package service;

import java.util.PriorityQueue;
import model.SeatInventory;

public class SeatAllocationService {

    public String[] allocate(SeatInventory inventory, String berthPreference, int passengerAge) {
        String pref = (berthPreference == null || berthPreference.isEmpty())
                ? "NONE" : berthPreference.trim().toUpperCase();
        boolean isSenior = passengerAge >= 60;

        PriorityQueue<int[]> pq = new PriorityQueue<>((a, b) -> {
            if (b[0] != a[0]) return Integer.compare(b[0], a[0]);
            if (a[1] != b[1]) return Integer.compare(a[1], b[1]);
            return Integer.compare(a[2], b[2]);
        });

        for (int c = 0; c < inventory.getCoaches(); c++) {
            for (int s = 0; s < inventory.getSeatsPerCoach(); s++) {
                if (!inventory.isOccupied(c, s)) {
                    String berth = SeatInventory.getBerthType(s + 1);
                    int score = scoreSeat(berth, pref, isSenior);
                    pq.offer(new int[] { score, c, s });
                }
            }
        }

        if (pq.isEmpty()) return null;
        int[] best = pq.poll();
        int coachIdx = best[1];
        int seatIdx = best[2];
        if (!inventory.allocateSeat(coachIdx, seatIdx)) return null;

        String coachCode = SeatInventory.formatCoachCode(inventory.getTravelClass(), coachIdx + 1);
        int seatNumber = seatIdx + 1;
        String berthType = SeatInventory.getBerthType(seatNumber);
        return new String[] { coachCode, String.valueOf(seatNumber), berthType };
    }

    private int scoreSeat(String berth, String pref, boolean isSenior) {
        int score = 0;
        if (!"NONE".equals(pref) && berth.equals(pref)) score += 100;
        boolean isLowerFamily = "LB".equals(berth) || "SL".equals(berth);
        if (isSenior && isLowerFamily) {
            score += 50;
            if ("LB".equals(berth)) score += 10;
        } else if (isLowerFamily && ("LB".equals(pref) || "SL".equals(pref))) {
            score += 20;
        }
        return score;
    }
}
