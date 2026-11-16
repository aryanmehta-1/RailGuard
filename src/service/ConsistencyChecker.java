package service;

import dao.Repository;
import exception.RailGuardException;
import java.io.File;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import model.Booking;
import model.DelayEvent;
import model.Refund;
import model.SeatInventory;
import model.Train;
import model.User;
import model.WaitlistEntry;
import util.BackupManager;
import util.FileHelper;
import util.IdGenerator;
import util.Validator;

public class ConsistencyChecker {

    private final File dataDir;
    private final File auditFile;
    private final BackupManager backupManager;
    private final Repository<User> userRepo;
    private final Repository<Train> trainRepo;
    private final Repository<SeatInventory> inventoryRepo;
    private final Repository<Booking> bookingRepo;
    private final Repository<WaitlistEntry> waitlistRepo;
    private final Repository<Refund> refundRepo;
    private final Repository<DelayEvent> delayRepo;
    private final BookingService bookingService;
    private final CancellationService cancellationService;
    private final SeatAllocationService seatAllocationService;
    private final WaitlistService waitlistService;

    private final LinkedHashSet<String> issues = new LinkedHashSet<>();

    public ConsistencyChecker(
            File dataDir, File auditFile, BackupManager backupManager,
            Repository<User> userRepo, Repository<Train> trainRepo,
            Repository<SeatInventory> inventoryRepo, Repository<Booking> bookingRepo,
            Repository<WaitlistEntry> waitlistRepo, Repository<Refund> refundRepo,
            Repository<DelayEvent> delayRepo,
            BookingService bookingService, CancellationService cancellationService,
            SeatAllocationService seatAllocationService, WaitlistService waitlistService) {
        this.dataDir = dataDir;
        this.auditFile = auditFile;
        this.backupManager = backupManager;
        this.userRepo = userRepo;
        this.trainRepo = trainRepo;
        this.inventoryRepo = inventoryRepo;
        this.bookingRepo = bookingRepo;
        this.waitlistRepo = waitlistRepo;
        this.refundRepo = refundRepo;
        this.delayRepo = delayRepo;
        this.bookingService = bookingService;
        this.cancellationService = cancellationService;
        this.seatAllocationService = seatAllocationService;
        this.waitlistService = waitlistService;
    }

    public static <T extends Comparable<T>> boolean isSortedAscending(List<T> list) {
        if (list == null || list.size() <= 1) return true;
        for (int i = 1; i < list.size(); i++) {
            if (list.get(i - 1).compareTo(list.get(i)) > 0) return false;
        }
        return true;
    }

    public LinkedHashSet<String> reconcile() throws RailGuardException {
        issues.clear();
        boolean repairSnapshotTaken = false;
        boolean bookingsDirty = false;
        boolean inventoryDirty = false;
        boolean waitlistDirty = false;
        boolean refundsDirty = false;

        List<String> recovered = FileHelper.recoverInterruptedWrites(dataDir, auditFile);
        for (String r : recovered) issues.add("Recovery: " + r);

        List<Booking> bookings = bookingRepo.findAll();
        bookings.sort(Comparator.comparingLong(Booking::getBookedAt));
        for (Booking b : bookings) {
            if (userRepo.findById(b.getPassengerId()) == null) {
                issues.add("Orphan user reference in booking " + b.getPnr() + ": " + b.getPassengerId());
            }
            Train t = trainRepo.findById(b.getTrainNo());
            if (t == null) {
                issues.add("Orphan train reference in booking " + b.getPnr() + ": " + b.getTrainNo());
            } else if (t.hasClass(b.getTravelClass())
                    && inventoryRepo.findById(b.getInventoryKey()) == null) {
                if (!repairSnapshotTaken) {
                    backupManager.createSnapshot("pre_reconcile");
                    repairSnapshotTaken = true;
                }
                bookingService.getOrCreateInventory(b.getTrainNo(), b.getJourneyDate(), b.getTravelClass());
                issues.add("Recreated missing inventory: " + b.getInventoryKey());
                inventoryDirty = true;
            }
        }

        Set<String> seenPnrs = new HashSet<>();
        Set<String> seenRequestIds = new HashSet<>();
        for (Booking b : bookings) {
            if (!seenPnrs.add(b.getPnr())) issues.add("Duplicate PNR detected: " + b.getPnr());
            if (!seenRequestIds.add(b.getRequestId()) && !Booking.STATUS_CANCELLED.equals(b.getStatus())) {
                if (!repairSnapshotTaken) {
                    backupManager.createSnapshot("pre_reconcile");
                    repairSnapshotTaken = true;
                }
                b.setStatus(Booking.STATUS_CANCELLED);
                b.setCancelledAt(System.currentTimeMillis());
                b.clearSeatAssignment();
                bookingsDirty = true;
                String key = Refund.makeUniqueKey(b.getPnr(), Refund.TYPE_CANCELLATION, "");
                if (!cancellationService.hasExistingRefund(key)) {
                    Refund ref = new Refund(
                            IdGenerator.nextRefundId(), b.getPnr(),
                            Refund.TYPE_CANCELLATION, b.getFare(), 100.0,
                            Refund.STATUS_PROCESSED, System.currentTimeMillis(),
                            "", "DUPLICATE_REQUEST");
                    refundRepo.save(ref);
                    refundsDirty = true;
                }
                issues.add("Cancelled duplicate requestId booking: " + b.getPnr());
            }
        }

        Map<String, String> seatOwner = new HashMap<>();
        Map<String, SeatInventory> invMap = new HashMap<>();
        for (SeatInventory inv : inventoryRepo.findAll()) invMap.put(inv.getKey(), inv);

        Map<String, String> originalEncodings = new HashMap<>();
        for (SeatInventory inv : invMap.values()) {
            originalEncodings.put(inv.getKey(), inv.encodeMatrix());
            inv.clearAll();
        }

        for (Booking b : bookings) {
            if (!Booking.STATUS_CONFIRMED.equals(b.getStatus())) continue;
            SeatInventory inv = invMap.get(b.getInventoryKey());
            if (inv == null) continue;
            int cIdx = SeatInventory.parseCoachIndex(b.getCoach());
            int sIdx = b.getSeatNumber() - 1;
            boolean validCoords = cIdx >= 0 && cIdx < inv.getCoaches()
                    && sIdx >= 0 && sIdx < inv.getSeatsPerCoach();
            if (!validCoords) {
                issues.add("Invalid seat coordinates on CONFIRMED booking " + b.getPnr());
                continue;
            }
            String cellKey = inv.getKey() + "|" + cIdx + "|" + sIdx;
            if (seatOwner.containsKey(cellKey)) {
                if (!repairSnapshotTaken) {
                    backupManager.createSnapshot("pre_reconcile");
                    repairSnapshotTaken = true;
                }
                String[] newSeat = seatAllocationService.allocate(inv, b.getBerthPreference(), b.getAge());
                if (newSeat != null) {
                    b.setSeatAssignment(newSeat[0], Integer.parseInt(newSeat[1]), newSeat[2]);
                    issues.add("Resolved double-booked seat by reallocating " + b.getPnr());
                } else {
                    b.setStatus(Booking.STATUS_WAITING);
                    b.clearSeatAssignment();
                    issues.add("Moved conflicting booking " + b.getPnr() + " to WAITING");
                }
                bookingsDirty = true;
            } else {
                inv.allocateSeat(cIdx, sIdx);
                seatOwner.put(cellKey, b.getPnr());
            }
        }

        for (SeatInventory inv : invMap.values()) {
            if (!inv.encodeMatrix().equals(originalEncodings.get(inv.getKey()))) {
                inventoryDirty = true;
                issues.add("Repaired seatMatrix mismatch for " + inv.getKey());
            }
        }

        for (Booking b : bookings) {
            if (Booking.STATUS_CONFIRMED.equals(b.getStatus())
                    && (b.getCoach().isEmpty() || b.getSeatNumber() <= 0)) {
                issues.add("CONFIRMED booking missing seat assignment: " + b.getPnr());
            }
            if ((Booking.STATUS_RAC.equals(b.getStatus()) || Booking.STATUS_WAITING.equals(b.getStatus()))
                    && b.getSeatNumber() > 0) {
                issues.add("Non-confirmed booking holds seat number: " + b.getPnr());
            }
            if (Booking.STATUS_CANCELLED.equals(b.getStatus()) && b.getCancelledAt() <= 0) {
                issues.add("CANCELLED booking missing cancelledAt: " + b.getPnr());
            }
            if (Booking.STATUS_NO_SHOW.equals(b.getStatus()) && b.getNoShowPhase().isEmpty()) {
                issues.add("NO_SHOW booking missing noShowPhase: " + b.getPnr());
            }
        }

        waitlistDirty |= reconcileWaitlist(bookings);

        waitlistService.rebuildQueuesFromRepo();
        for (SeatInventory inv : invMap.values()) {
            while (inv.countFree() > 0
                    && (waitlistService.countActive(inv.getKey(), WaitlistEntry.TYPE_RAC) > 0
                    || waitlistService.countActive(inv.getKey(), WaitlistEntry.TYPE_WL) > 0)) {
                Booking promoted = waitlistService.promoteAfterRelease(inv);
                if (promoted == null) break;
                issues.add("Completed pending promotion for " + promoted.getPnr());
                bookingsDirty = true;
                inventoryDirty = true;
                waitlistDirty = true;
            }
        }

        refundsDirty |= reconcileRefunds(bookings);
        reseedIdGenerator();

        if (bookingsDirty) bookingRepo.saveAll();
        if (inventoryDirty) inventoryRepo.saveAll();
        if (waitlistDirty) waitlistRepo.saveAll();
        if (refundsDirty) refundRepo.saveAll();

        bookingService.rebuildCaches();
        waitlistService.rebuildQueuesFromRepo();

        for (String issue : issues) FileHelper.appendAudit(auditFile, "RECONCILE", issue);
        return new LinkedHashSet<>(issues);
    }

    private boolean reconcileWaitlist(List<Booking> bookings) throws RailGuardException {
        boolean dirty = false;
        Map<String, Booking> bookingMap = new HashMap<>();
        for (Booking b : bookings) bookingMap.put(b.getPnr(), b);

        List<WaitlistEntry> allEntries = waitlistRepo.findAll();
        Collections.sort(allEntries);
        Set<String> activePnrs = new HashSet<>();

        Iterator<WaitlistEntry> it = allEntries.iterator();
        while (it.hasNext()) {
            WaitlistEntry e = it.next();
            Booking b = bookingMap.get(e.getPnr());
            if (b == null) {
                issues.add("Orphan waitlist entry: " + e.getEntryId());
                if (WaitlistEntry.STATE_ACTIVE.equals(e.getState())) {
                    e.setState(WaitlistEntry.STATE_CANCELLED);
                    dirty = true;
                }
                continue;
            }
            if (WaitlistEntry.STATE_ACTIVE.equals(e.getState())) {
                if (Booking.STATUS_CONFIRMED.equals(b.getStatus())) {
                    e.setState(WaitlistEntry.STATE_PROMOTED);
                    e.setPosition(0);
                    dirty = true;
                    issues.add("Marked stale active waitlist entry PROMOTED: " + e.getEntryId());
                } else if (Booking.STATUS_CANCELLED.equals(b.getStatus())
                        || Booking.STATUS_NO_SHOW.equals(b.getStatus())) {
                    e.setState(WaitlistEntry.STATE_CANCELLED);
                    e.setPosition(0);
                    dirty = true;
                    issues.add("Marked stale active waitlist entry CANCELLED: " + e.getEntryId());
                } else if (!activePnrs.add(e.getPnr())) {
                    e.setState(WaitlistEntry.STATE_CANCELLED);
                    e.setPosition(0);
                    dirty = true;
                    issues.add("Cancelled duplicate active waitlist entry: " + e.getEntryId());
                }
            }
        }

        for (Booking b : bookings) {
            if ((Booking.STATUS_RAC.equals(b.getStatus()) || Booking.STATUS_WAITING.equals(b.getStatus()))
                    && !activePnrs.contains(b.getPnr())) {
                String type = Booking.STATUS_RAC.equals(b.getStatus())
                        ? WaitlistEntry.TYPE_RAC : WaitlistEntry.TYPE_WL;
                waitlistService.addToQueue(b, type);
                dirty = true;
                issues.add("Created missing waitlist entry for " + b.getPnr());
            }
        }

        List<WaitlistEntry> activeOnly = waitlistRepo.findWhere(
                e -> WaitlistEntry.STATE_ACTIVE.equals(e.getState()));
        Collections.sort(activeOnly);
        if (!isSortedAscending(activeOnly)) issues.add("Active waitlist ordering anomaly detected.");
        return dirty;
    }

    private boolean reconcileRefunds(List<Booking> bookings) throws RailGuardException {
        boolean dirty = false;
        Map<String, Booking> bookingMap = new HashMap<>();
        for (Booking b : bookings) bookingMap.put(b.getPnr(), b);

        Set<String> seenKeys = new HashSet<>();
        for (Refund r : refundRepo.findAll()) {
            Booking b = bookingMap.get(r.getPnr());
            if (b == null) {
                issues.add("Orphan refund for missing PNR: " + r.getRefundId());
                continue;
            }
            if (r.getAmount() > b.getFare() + 0.01) issues.add("Refund exceeds fare for " + r.getRefundId());
            if (Refund.STATUS_PROCESSED.equals(r.getStatus()) && !seenKeys.add(r.getUniqueKey())) {
                r.setStatus(Refund.STATUS_VOID_DUPLICATE);
                dirty = true;
                issues.add("Voided duplicate refund: " + r.getRefundId());
            }
        }

        for (Booking b : bookings) {
            if (Booking.STATUS_CANCELLED.equals(b.getStatus())) {
                String key = Refund.makeUniqueKey(b.getPnr(), Refund.TYPE_CANCELLATION, "");
                if (!seenKeys.contains(key)) {
                    String cancelDay = b.getCancelledAt() > 0
                            ? Validator.todayFromMillis(b.getCancelledAt()) : Validator.today();
                    double amt = cancellationService.calculateRefund(b, cancelDay);
                    double pct = b.getFare() > 0 ? (amt * 100.0 / b.getFare()) : 0.0;
                    Refund r = new Refund(
                            IdGenerator.nextRefundId(), b.getPnr(),
                            Refund.TYPE_CANCELLATION, amt, pct,
                            Refund.STATUS_PROCESSED, System.currentTimeMillis(),
                            "", "Reconciled cancellation refund");
                    refundRepo.save(r);
                    seenKeys.add(key);
                    dirty = true;
                    issues.add("Created missing cancellation refund for " + b.getPnr());
                }
            }
        }
        return dirty;
    }

    private void reseedIdGenerator() {
        for (User u : userRepo.findAll()) IdGenerator.observeUserId(u.getUserId());
        for (Booking b : bookingRepo.findAll()) {
            IdGenerator.observePnr(b.getPnr());
            IdGenerator.observeRequestId(b.getRequestId());
        }
        for (WaitlistEntry w : waitlistRepo.findAll()) IdGenerator.observeEntryId(w.getEntryId());
        for (Refund r : refundRepo.findAll()) IdGenerator.observeRefundId(r.getRefundId());
        for (DelayEvent d : delayRepo.findAll()) IdGenerator.observeDelayId(d.getDelayId());
    }
}
