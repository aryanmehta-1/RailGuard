package service;

import dao.Repository;
import exception.RailGuardException;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import model.Booking;
import model.Refund;
import model.SeatInventory;
import util.FileHelper;
import util.IdGenerator;
import util.Validator;

public class CancellationService implements CancellationOperations {

    private final Repository<Booking> bookingRepo;
    private final Repository<SeatInventory> inventoryRepo;
    private final Repository<Refund> refundRepo;
    private final BookingService bookingService;
    private final WaitlistService waitlistService;
    private final File auditFile;

    public CancellationService(
            Repository<Booking> bookingRepo,
            Repository<SeatInventory> inventoryRepo,
            Repository<Refund> refundRepo,
            BookingService bookingService,
            WaitlistService waitlistService,
            File auditFile) {
        this.bookingRepo = bookingRepo;
        this.inventoryRepo = inventoryRepo;
        this.refundRepo = refundRepo;
        this.bookingService = bookingService;
        this.waitlistService = waitlistService;
        this.auditFile = auditFile;
    }

    @Override
    public Refund cancelTicket(String pnr, String passengerId) throws RailGuardException {
        return cancelTicketOnDate(pnr, passengerId, Validator.today());
    }

    public Refund cancelTicketOnDate(String pnr, String passengerId, String today)
            throws RailGuardException {
        Booking booking = bookingService.getBookingByPnr(pnr);
        if (passengerId != null && !booking.getPassengerId().equals(passengerId)) {
            throw new RailGuardException("UNAUTHORIZED", "You can only cancel your own booking.");
        }
        String currentStatus = booking.getStatus();
        if (Booking.STATUS_CANCELLED.equals(currentStatus)) {
            throw new RailGuardException("ALREADY_CANCELLED", "Ticket " + pnr + " is already cancelled.");
        }
        if (Booking.STATUS_NO_SHOW.equals(currentStatus) || Booking.STATUS_COMPLETED.equals(currentStatus)) {
            throw new RailGuardException("NOT_CANCELLABLE",
                    "Ticket " + pnr + " cannot be cancelled in status: " + currentStatus);
        }

        SeatInventory inventory = bookingService.getOrCreateInventory(
                booking.getTrainNo(), booking.getJourneyDate(), booking.getTravelClass());

        synchronized (inventory) {
            if (Booking.STATUS_CANCELLED.equals(booking.getStatus())) {
                throw new RailGuardException("ALREADY_CANCELLED", "Ticket " + pnr + " is already cancelled.");
            }
            String refundKey = Refund.makeUniqueKey(booking.getPnr(), Refund.TYPE_CANCELLATION, "");
            if (hasExistingRefund(refundKey)) {
                throw new RailGuardException("DUPLICATE_REFUND",
                        "Cancellation refund already processed for " + booking.getPnr());
            }

            boolean wasConfirmed = Booking.STATUS_CONFIRMED.equals(booking.getStatus());
            int coachIdx = SeatInventory.parseCoachIndex(booking.getCoach());
            int seatIdx = booking.getSeatNumber() - 1;

            double refundAmt = calculateRefund(booking, today);
            double pct = booking.getFare() > 0 ? (refundAmt * 100.0 / booking.getFare()) : 0.0;

            booking.setStatus(Booking.STATUS_CANCELLED);
            booking.setCancelledAt(System.currentTimeMillis());
            booking.clearSeatAssignment();
            bookingRepo.save(booking);

            Refund refund = new Refund(
                    IdGenerator.nextRefundId(), booking.getPnr(),
                    Refund.TYPE_CANCELLATION, refundAmt, pct,
                    Refund.STATUS_PROCESSED, System.currentTimeMillis(),
                    "", "Passenger cancellation");
            refundRepo.save(refund);

            if (wasConfirmed && coachIdx >= 0 && seatIdx >= 0) {
                inventory.releaseSeat(coachIdx, seatIdx);
                inventoryRepo.save(inventory);
                waitlistService.promoteAfterRelease(inventory);
            } else {
                waitlistService.removeFromQueue(inventory.getKey(), booking.getPnr());
            }

            FileHelper.appendAudit(auditFile, "BOOKING_CANCELLED",
                    booking.getPnr() + " refund=Rs." + String.format("%.2f", refundAmt));
            return refund;
        }
    }

    @Override
    public double calculateRefund(Booking booking, String today) {
        if (Booking.STATUS_RAC.equals(booking.getStatus())
                || Booking.STATUS_WAITING.equals(booking.getStatus())) {
            return Math.max(0.0, Math.round(booking.getFare() - 15.0));
        }
        long daysBefore = Validator.daysBetween(today, booking.getJourneyDate());
        double pct;
        if (daysBefore >= 2) pct = 0.90;
        else if (daysBefore == 1) pct = 0.75;
        else if (daysBefore == 0) pct = 0.50;
        else pct = 0.0;
        return Math.round(booking.getFare() * pct);
    }

    @Override
    public List<Refund> getRefundHistory(String passengerId) {
        Set<String> myPnrs = new HashSet<>();
        for (Booking b : bookingRepo.findWhere(bk -> bk.getPassengerId().equals(passengerId))) {
            myPnrs.add(b.getPnr());
        }
        List<Refund> result = new ArrayList<>();
        for (Refund r : refundRepo.findAll()) {
            if (myPnrs.contains(r.getPnr())) result.add(r);
        }
        return result;
    }

    public boolean hasExistingRefund(String uniqueKey) {
        for (Refund r : refundRepo.findAll()) {
            if (Refund.STATUS_PROCESSED.equals(r.getStatus()) && r.getUniqueKey().equals(uniqueKey)) {
                return true;
            }
        }
        return false;
    }
}
