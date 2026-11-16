package service;

import util.Validator;

public class FareService {

    private static final double PEAK_PERCENT = 5.0;
    private static final double TATKAL_PERCENT = 10.0;
    private static final double MAX_UPLIFT_PERCENT = 30.0;

    public double calculateFare(int distanceKm, double ratePerKm, double occupancyRatio, String journeyDate) {
        return calculateFare(distanceKm, ratePerKm, occupancyRatio, journeyDate, Validator.today());
    }

    public double calculateFare(
            int distanceKm, double ratePerKm, double occupancyRatio,
            String journeyDate, String bookingDate) {
        return computeFareParts(distanceKm, ratePerKm, occupancyRatio, journeyDate, bookingDate)[5];
    }

    public String buildFareBreakdown(
            int distanceKm, double ratePerKm, double occupancyRatio,
            String journeyDate, String bookingDate) {
        double[] p = computeFareParts(distanceKm, ratePerKm, occupancyRatio, journeyDate, bookingDate);
        return String.format("Base=%.0f|Demand=+%.0f%%|Peak=+%.0f%%|Tatkal=+%.0f%%|TotalUplift=+%.0f%%|Final=%.0f",
                p[0], p[1], p[2], p[3], p[4], p[5]);
    }

    private double[] computeFareParts(
            int distanceKm, double ratePerKm, double occupancyRatio,
            String journeyDate, String bookingDate) {
        double base = Math.max(50.0, distanceKm * ratePerKm);
        double demandPct = computeDemandPercent(occupancyRatio);
        double peakPct = isPeakMonth(journeyDate) ? PEAK_PERCENT : 0.0;
        long daysAhead = Validator.daysBetween(bookingDate, journeyDate);
        double tatkalPct = (daysAhead >= 0 && daysAhead <= 2) ? TATKAL_PERCENT : 0.0;
        double totalUplift = Math.min(MAX_UPLIFT_PERCENT, demandPct + peakPct + tatkalPct);
        double finalFare = Math.round(base * (1.0 + totalUplift / 100.0));
        return new double[] { base, demandPct, peakPct, tatkalPct, totalUplift, finalFare };
    }

    private double computeDemandPercent(double occupancyRatio) {
        if (occupancyRatio >= 0.90) return 15.0;
        if (occupancyRatio >= 0.75) return 10.0;
        if (occupancyRatio >= 0.50) return 5.0;
        return 0.0;
    }

    private boolean isPeakMonth(String journeyDate) {
        int m = Validator.extractMonth(journeyDate);
        return m == 5 || m == 6 || m == 12;
    }
}
