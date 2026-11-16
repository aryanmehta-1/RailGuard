package service;

import dao.Repository;
import exception.RailGuardException;
import java.io.File;
import java.util.List;
import model.Booking;
import model.DelayEvent;
import model.Refund;
import model.SeatInventory;
import util.FileHelper;
import util.IdGenerator;

public class DisruptionService {

    private final Repository<DelayEvent> delayRepo;
    private final Repository<Refund> refundRepo;
    private final BookingService bookingService;
    private final CancellationService cancellationService;
    private final File auditFile;

    public DisruptionService(
            Repository<DelayEvent> delayRepo,
            Repository<Refund> refundRepo,
            BookingService bookingService,
            CancellationService cancellationService,
            File auditFile) {
        this.delayRepo = delayRepo;
        this.refundRepo = refundRepo;
        this.bookingService = bookingService;
        this.cancellationService = cancellationService;
        this.auditFile = auditFile;
    }

    public List<DelayEvent> getDelaysForTrain(String trainNo, String journeyDate) {
        String tNo = trainNo == null ? "" : trainNo.trim().toUpperCase();
        return delayRepo.findWhere(d -> d.getTrainNo().equals(tNo)
                && (journeyDate == null || journeyDate.isEmpty() || d.getJourneyDate().equals(journeyDate)));
    }

    public List<DelayEvent> getAllDelays() {
        return delayRepo.findAll();
    }

    public Refund claimDelayCompensation(String pnr, String passengerId, String delayId)
            throws RailGuardException {
        Booking booking = bookingService.getBookingByPnr(pnr);
        if (passengerId != null && !booking.getPassengerId().equals(passengerId)) {
            throw new RailGuardException("UNAUTHORIZED", "Booking does not belong to this passenger.");
        }
        if (!Booking.STATUS_CONFIRMED.equals(booking.getStatus())
                && !Booking.STATUS_RAC.equals(booking.getStatus())
                && !Booking.STATUS_COMPLETED.equals(booking.getStatus())) {
            throw new RailGuardException("NOT_ELIGIBLE",
                    "Only CONFIRMED/RAC/COMPLETED passengers qualify for delay compensation.");
        }

        DelayEvent delay = delayRepo.findById(delayId);
        if (delay == null) {
            throw new RailGuardException("DELAY_NOT_FOUND", "Delay event not found: " + delayId);
        }
        if (!delay.getTrainNo().equals(booking.getTrainNo())
                || !delay.getJourneyDate().equals(booking.getJourneyDate())) {
            throw new RailGuardException("DELAY_MISMATCH",
                    "Delay event does not match this booking train and date.");
        }
        if (delay.getEligiblePercent() <= 0.0) {
            throw new RailGuardException("BELOW_THRESHOLD",
                    "Delay under 60 minutes does not qualify for compensation.");
        }

        SeatInventory inventory = bookingService.getOrCreateInventory(
                booking.getTrainNo(), booking.getJourneyDate(), booking.getTravelClass());

        synchronized (inventory) {
            String key = Refund.makeUniqueKey(booking.getPnr(), Refund.TYPE_DELAY, delay.getDelayId());
            if (cancellationService.hasExistingRefund(key)) {
                throw new RailGuardException("ALREADY_CLAIMED",
                        "Delay compensation already claimed for PNR " + booking.getPnr()
                                + " and delay " + delay.getDelayId());
            }
            double amount = Math.round(booking.getFare() * (delay.getEligiblePercent() / 100.0));
            Refund refund = new Refund(
                    IdGenerator.nextRefundId(), booking.getPnr(),
                    Refund.TYPE_DELAY, amount, delay.getEligiblePercent(),
                    Refund.STATUS_PROCESSED, System.currentTimeMillis(),
                    delay.getDelayId(), "Delay compensation (" + delay.getDelayMinutes() + " min)");
            refundRepo.save(refund);
            FileHelper.appendAudit(auditFile, "DELAY_REFUND",
                    refund.getRefundId() + " pnr=" + booking.getPnr() + " amt=Rs." + amount);
            return refund;
        }
    }
}
