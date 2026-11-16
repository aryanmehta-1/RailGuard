package service;

import dao.Repository;
import exception.RailGuardException;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedList;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import model.Booking;
import model.SeatInventory;
import model.WaitlistEntry;
import util.FileHelper;
import util.IdGenerator;
import util.Validator;

public class WaitlistService {

    private final Repository<WaitlistEntry> waitlistRepo;
    private final Repository<Booking> bookingRepo;
    private final Repository<SeatInventory> inventoryRepo;
    private final SeatAllocationService seatAllocationService;
    private final File auditFile;

    private final Map<String, LinkedList<WaitlistEntry>> queues = new HashMap<>();

    public WaitlistService(
            Repository<WaitlistEntry> waitlistRepo,
            Repository<Booking> bookingRepo,
            Repository<SeatInventory> inventoryRepo,
            SeatAllocationService seatAllocationService,
            File auditFile) {
        this.waitlistRepo = waitlistRepo;
        this.bookingRepo = bookingRepo;
        this.inventoryRepo = inventoryRepo;
        this.seatAllocationService = seatAllocationService;
        this.auditFile = auditFile;
        rebuildQueuesFromRepo();
    }

    public synchronized void rebuildQueuesFromRepo() {
        queues.clear();
        List<WaitlistEntry> active = waitlistRepo.findWhere(e -> WaitlistEntry.STATE_ACTIVE.equals(e.getState()));
        Collections.sort(active);
        for (WaitlistEntry e : active) {
            getQueue(e.getInventoryKey(), e.getType()).addLast(e);
        }
        for (LinkedList<WaitlistEntry> q : queues.values()) {
            renumberPositions(q);
        }
    }

    private LinkedList<WaitlistEntry> getQueue(String inventoryKey, String type) {
        String qKey = inventoryKey + "|" + type;
        LinkedList<WaitlistEntry> list = queues.get(qKey);
        if (list == null) {
            list = new LinkedList<>();
            queues.put(qKey, list);
        }
        return list;
    }

    public synchronized int countActive(String inventoryKey, String type) {
        return getQueue(inventoryKey, type).size();
    }

    public synchronized WaitlistEntry addToQueue(Booking booking, String type) throws RailGuardException {
        Deque<WaitlistEntry> deque = getQueue(booking.getInventoryKey(), type);
        int pos = deque.size() + 1;
        WaitlistEntry entry = new WaitlistEntry(
                IdGenerator.nextEntryId(), booking.getPnr(),
                booking.getTrainNo(), booking.getJourneyDate(), booking.getTravelClass(),
                type, pos, WaitlistEntry.STATE_ACTIVE, System.currentTimeMillis(), 0L);
        deque.addLast(entry);
        waitlistRepo.save(entry);
        FileHelper.appendAudit(auditFile, "WAITLIST_ADD", entry.getEntryId() + " pnr=" + booking.getPnr()
                + " type=" + type + " pos=" + pos);
        return entry;
    }

    public synchronized boolean removeFromQueue(String inventoryKey, String pnr) throws RailGuardException {
        boolean removed = false;
        for (String type : new String[] { WaitlistEntry.TYPE_RAC, WaitlistEntry.TYPE_WL }) {
            LinkedList<WaitlistEntry> list = getQueue(inventoryKey, type);
            Iterator<WaitlistEntry> it = list.iterator();
            while (it.hasNext()) {
                WaitlistEntry e = it.next();
                if (e.getPnr().equals(pnr)) {
                    it.remove();
                    e.setState(WaitlistEntry.STATE_CANCELLED);
                    e.setPosition(0);
                    removed = true;
                }
            }
            if (removed) renumberPositions(list);
        }
        if (removed) waitlistRepo.saveAll();
        return removed;
    }

    public synchronized void renumberPositions(List<WaitlistEntry> list) {
        ListIterator<WaitlistEntry> li = list.listIterator();
        while (li.hasNext()) {
            int idx = li.nextIndex();
            WaitlistEntry e = li.next();
            e.setPosition(idx + 1);
        }
    }

    public synchronized Booking promoteAfterRelease(SeatInventory inventory) throws RailGuardException {
        if (inventory.countFree() <= 0) return null;
        String invKey = inventory.getKey();
        Deque<WaitlistEntry> racDeque = getQueue(invKey, WaitlistEntry.TYPE_RAC);
        Deque<WaitlistEntry> wlDeque = getQueue(invKey, WaitlistEntry.TYPE_WL);

        WaitlistEntry candidate = null;
        boolean fromRac = false;
        if (!racDeque.isEmpty()) {
            candidate = racDeque.pollFirst();
            fromRac = true;
        } else if (!wlDeque.isEmpty()) {
            candidate = wlDeque.pollFirst();
        }

        if (candidate == null || !WaitlistEntry.STATE_ACTIVE.equals(candidate.getState())) return null;

        Booking promotedBooking = bookingRepo.findById(candidate.getPnr());
        if (promotedBooking == null
                || (!Booking.STATUS_RAC.equals(promotedBooking.getStatus())
                && !Booking.STATUS_WAITING.equals(promotedBooking.getStatus()))) {
            return null;
        }

        String[] seat = seatAllocationService.allocate(
                inventory, promotedBooking.getBerthPreference(), promotedBooking.getAge());
        if (seat == null) {
            if (fromRac) racDeque.addFirst(candidate);
            else wlDeque.addFirst(candidate);
            return null;
        }

        String prevStatus = promotedBooking.getStatus();
        try {
            promotedBooking.setStatus(Booking.STATUS_CONFIRMED);
            promotedBooking.setSeatAssignment(seat[0], Integer.parseInt(seat[1]), seat[2]);
            bookingRepo.save(promotedBooking);

            candidate.setState(WaitlistEntry.STATE_PROMOTED);
            candidate.setPosition(0);
            candidate.setPromotedAt(System.currentTimeMillis());
            renumberPositions((List<WaitlistEntry>) (fromRac ? racDeque : wlDeque));
            waitlistRepo.saveAll();

            inventoryRepo.save(inventory);
        } catch (RailGuardException e) {
            int cIdx = SeatInventory.parseCoachIndex(seat[0]);
            int sIdx = Integer.parseInt(seat[1]) - 1;
            inventory.releaseSeat(cIdx, sIdx);
            promotedBooking.setStatus(prevStatus);
            promotedBooking.clearSeatAssignment();
            if (fromRac) racDeque.addFirst(candidate);
            else wlDeque.addFirst(candidate);
            throw e;
        }

        FileHelper.appendAudit(auditFile, "PROMOTE_CONFIRMED",
                promotedBooking.getPnr() + " -> " + seat[0] + "-" + seat[1] + " (" + seat[2] + ")");

        if (fromRac && !wlDeque.isEmpty() && racDeque.size() < inventory.getRacCapacity()) {
            promoteWlToRac(racDeque, wlDeque);
        }
        return promotedBooking;
    }

    private void promoteWlToRac(
            Deque<WaitlistEntry> racDeque,
            Deque<WaitlistEntry> wlDeque) throws RailGuardException {
        WaitlistEntry wlEntry = wlDeque.pollFirst();
        if (wlEntry == null) return;
        Booking b = bookingRepo.findById(wlEntry.getPnr());
        if (b == null || !Booking.STATUS_WAITING.equals(b.getStatus())) return;

        b.setStatus(Booking.STATUS_RAC);
        bookingRepo.save(b);

        wlEntry.setType(WaitlistEntry.TYPE_RAC);
        racDeque.addLast(wlEntry);
        renumberPositions((List<WaitlistEntry>) racDeque);
        renumberPositions((List<WaitlistEntry>) wlDeque);
        waitlistRepo.saveAll();

        FileHelper.appendAudit(auditFile, "PROMOTE_RAC", b.getPnr() + " WL -> RAC#" + wlEntry.getPosition());
    }

    public synchronized WaitlistEntry findActiveEntryByPnr(String pnr) {
        for (LinkedList<WaitlistEntry> list : queues.values()) {
            for (WaitlistEntry e : list) {
                if (e.getPnr().equals(pnr)) return e;
            }
        }
        return null;
    }

    public String estimateConfirmation(Booking booking, SeatInventory inventory, String today) {
        if (!Booking.STATUS_WAITING.equals(booking.getStatus())) {
            return "Ticket " + booking.getPnr() + " is currently " + booking.getStatus() + " (not WAITING).";
        }
        WaitlistEntry entry = findActiveEntryByPnr(booking.getPnr());
        int position = entry == null ? 1 : entry.getPosition();

        List<String> statuses = new ArrayList<>();
        for (Booking b : bookingRepo.findAll()) {
            if (b.getTrainNo().equals(booking.getTrainNo())
                    && b.getTravelClass().equals(booking.getTravelClass())) {
                statuses.add(b.getStatus());
            }
        }
        int total = statuses.size();
        int cancelled = Collections.frequency(statuses, Booking.STATUS_CANCELLED);
        double rate = total == 0 ? 0.15 : (double) cancelled / total;

        long daysRemaining = Validator.daysBetween(today, booking.getJourneyDate());
        double daysFactor = daysRemaining >= 15 ? 1.0 : (daysRemaining >= 7 ? 0.7 : 0.4);
        double expected = rate * Math.max(total, 5) * daysFactor;

        int racLeft = Math.max(0, inventory.getRacCapacity() - countActive(inventory.getKey(), WaitlistEntry.TYPE_RAC));
        String category;
        if (expected + racLeft >= position) category = "HIGH";
        else if (expected + racLeft >= 0.5 * position) category = "MODERATE";
        else category = "LOW";

        return String.format(
                "WL Estimate for %s | Position: WL#%d | Historical Cancellations: %d/%d (%.1f%%) | "
                        + "Days Left: %d | RAC Slots Left: %d | Category: %s (Estimate only - not guaranteed)",
                booking.getPnr(), position, cancelled, total, rate * 100.0,
                daysRemaining, racLeft, category);
    }
}
