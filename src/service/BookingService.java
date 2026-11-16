package service;

import dao.Repository;
import exception.RailGuardException;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Map;
import model.Booking;
import model.Passenger;
import model.Route;
import model.SeatInventory;
import model.Train;
import model.WaitlistEntry;
import util.FileHelper;
import util.IdGenerator;
import util.Validator;

public class BookingService implements BookingOperations {

    private final Repository<Booking> bookingRepo;
    private final Repository<SeatInventory> inventoryRepo;
    private final TrainOperations trainService;
    private final FareService fareService;
    private final SeatAllocationService seatAllocationService;
    private final WaitlistService waitlistService;
    private final File auditFile;

    private final Map<String, String> requestIndex = new HashMap<>();
    private final Map<String, SeatInventory> inventoryCache = new HashMap<>();

    public BookingService(
            Repository<Booking> bookingRepo,
            Repository<SeatInventory> inventoryRepo,
            TrainOperations trainService,
            FareService fareService,
            SeatAllocationService seatAllocationService,
            WaitlistService waitlistService,
            File auditFile) {
        this.bookingRepo = bookingRepo;
        this.inventoryRepo = inventoryRepo;
        this.trainService = trainService;
        this.fareService = fareService;
        this.seatAllocationService = seatAllocationService;
        this.waitlistService = waitlistService;
        this.auditFile = auditFile;
        rebuildCaches();
    }

    public synchronized void rebuildCaches() {
        requestIndex.clear();
        for (Booking b : bookingRepo.findAll()) {
            if (!requestIndex.containsKey(b.getRequestId())) {
                requestIndex.put(b.getRequestId(), b.getPnr());
            }
        }
        inventoryCache.clear();
        for (SeatInventory inv : inventoryRepo.findAll()) {
            inventoryCache.put(inv.getKey(), inv);
        }
    }

    @Override
    public synchronized SeatInventory getOrCreateInventory(
            String trainNo, String journeyDate, String travelClass) throws RailGuardException {
        Validator.requireValidDate(journeyDate, "Journey Date");
        Train train = trainService.findTrain(trainNo);
        String cls = Validator.requireNonEmpty(travelClass, "Travel Class").toUpperCase();
        if (!train.hasClass(cls)) {
            throw new RailGuardException("INVALID_CLASS",
                    "Class " + cls + " is not configured on train " + train.getTrainNo());
        }
        String key = SeatInventory.makeKey(train.getTrainNo(), journeyDate, cls);
        SeatInventory inv = inventoryCache.get(key);
        if (inv == null) {
            inv = inventoryRepo.findById(key);
            if (inv == null) {
                inv = new SeatInventory(
                        train.getTrainNo(), journeyDate, cls,
                        train.getCoaches(cls), train.getSeatsPerCoach(cls),
                        train.getRacCapacity(cls), train.getWlCapacity(cls));
                inventoryRepo.save(inv);
            }
            inventoryCache.put(key, inv);
        }
        return inv;
    }

    @Override
    public Booking bookTicket(
            String requestId, Passenger passenger, String trainNo, String journeyDate,
            String travelClass, String fromStation, String toStation,
            String travellerName, int age, String gender, String berthPreference)
            throws RailGuardException {
        return bookTicketOnDate(
                requestId, passenger, trainNo, journeyDate, travelClass,
                fromStation, toStation, travellerName, age, gender, berthPreference,
                Validator.today(), Validator.minuteOfDay());
    }

    public Booking bookTicketOnDate(
            String requestId, Passenger passenger, String trainNo, String journeyDate,
            String travelClass, String fromStation, String toStation,
            String travellerName, int age, String gender, String berthPreference,
            String today, int currentMinuteOfDay) throws RailGuardException {

        String reqId = Validator.requireNonEmpty(requestId, "Request ID");
        if (passenger == null) throw new RailGuardException("AUTH_REQUIRED", "Passenger login required.");
        Validator.requireValidDate(journeyDate, "Journey Date");
        Validator.validateAge(age);
        String cleanGender = Validator.validateGender(gender);
        String cleanPref = Validator.validateBerthPreference(berthPreference);

        synchronized (this) {
            String existingPnr = requestIndex.get(reqId);
            if (existingPnr != null) {
                Booking existing = bookingRepo.findById(existingPnr);
                if (existing != null) {
                    FileHelper.appendAudit(auditFile, "DUPLICATE_REQUEST",
                            "Returned existing booking " + existingPnr + " for requestId=" + reqId);
                    return existing;
                }
            }
        }

        Train train = trainService.findTrain(trainNo);
        if (!Train.STATUS_ACTIVE.equals(train.getStatus())) {
            throw new RailGuardException("TRAIN_CANCELLED", "Train " + train.getTrainNo() + " is cancelled.");
        }
        long daysAhead = Validator.daysBetween(today, journeyDate);
        int depMin = Validator.parseTimeToMinutes(train.getDepartureTime());
        if (daysAhead < 0 || (daysAhead == 0 && currentMinuteOfDay >= depMin)) {
            throw new RailGuardException("TRAIN_DEPARTED",
                    "Cannot book train " + train.getTrainNo() + " for departed date " + journeyDate);
        }

        Route route = trainService.findRoute(train.getRouteId());
        if (!route.covers(fromStation, toStation)) {
            throw new RailGuardException("INVALID_ROUTE",
                    "Train " + train.getTrainNo() + " does not cover " + fromStation + " -> " + toStation);
        }
        int distanceKm = route.distanceBetween(fromStation, toStation);
        String cls = Validator.requireNonEmpty(travelClass, "Travel Class").toUpperCase();
        double ratePerKm = train.getRatePerKm(cls);

        SeatInventory inventory = getOrCreateInventory(train.getTrainNo(), journeyDate, cls);

        synchronized (inventory) {
            synchronized (this) {
                String existingPnr = requestIndex.get(reqId);
                if (existingPnr != null) {
                    Booking existing = bookingRepo.findById(existingPnr);
                    if (existing != null) return existing;
                }
            }

            double occupancy = inventory.getOccupancyRatio();
            double fare = fareService.calculateFare(distanceKm, ratePerKm, occupancy, journeyDate, today);
            String breakdown = fareService.buildFareBreakdown(distanceKm, ratePerKm, occupancy, journeyDate, today);
            String pnr = IdGenerator.nextPnr();
            long now = System.currentTimeMillis();

            Booking booking = new Booking(
                    pnr, reqId, passenger.getUserId(),
                    train.getTrainNo(), journeyDate, cls,
                    fromStation.trim().toUpperCase(), toStation.trim().toUpperCase(),
                    travellerName, age, cleanGender, cleanPref,
                    fare, breakdown, now);

            String queueTypeToAdd = null;
            if (inventory.countFree() > 0) {
                String[] allocated = seatAllocationService.allocate(inventory, cleanPref, age);
                if (allocated == null) {
                    throw new RailGuardException("ALLOC_FAILED", "Seat allocation failed unexpectedly.");
                }
                booking.setStatus(Booking.STATUS_CONFIRMED);
                booking.setSeatAssignment(allocated[0], Integer.parseInt(allocated[1]), allocated[2]);
            } else if (waitlistService.countActive(inventory.getKey(), WaitlistEntry.TYPE_RAC)
                    < inventory.getRacCapacity()) {
                booking.setStatus(Booking.STATUS_RAC);
                queueTypeToAdd = WaitlistEntry.TYPE_RAC;
            } else if (waitlistService.countActive(inventory.getKey(), WaitlistEntry.TYPE_WL)
                    < inventory.getWlCapacity()) {
                booking.setStatus(Booking.STATUS_WAITING);
                queueTypeToAdd = WaitlistEntry.TYPE_WL;
            } else {
                throw new RailGuardException("FULL",
                        "No Confirmed, RAC, or Waiting-List capacity left for " + inventory.getKey());
            }

            bookingRepo.save(booking);
            synchronized (this) {
                requestIndex.put(reqId, pnr);
            }
            if (Booking.STATUS_CONFIRMED.equals(booking.getStatus())) {
                inventoryRepo.save(inventory);
            }
            if (queueTypeToAdd != null) {
                waitlistService.addToQueue(booking, queueTypeToAdd);
            }

            FileHelper.appendAudit(auditFile, "BOOKING_CREATED",
                    pnr + " train=" + train.getTrainNo() + " date=" + journeyDate
                            + " status=" + booking.getStatus() + " fare=" + fare);
            return booking;
        }
    }

    @Override
    public Booking getBookingByPnr(String pnr) throws RailGuardException {
        Booking b = bookingRepo.findById(pnr == null ? null : pnr.trim().toUpperCase());
        if (b == null) {
            throw new RailGuardException("PNR_NOT_FOUND", "No booking found for PNR: " + pnr);
        }
        return b;
    }

    @Override
    public List<Booking> getBookingHistory(String passengerId) {
        List<Booking> all = bookingRepo.findWhere(b -> b.getPassengerId().equals(passengerId));
        all.sort(Comparator.comparingLong(Booking::getBookedAt));
        List<Booking> recentFirst = new ArrayList<>();
        ListIterator<Booking> li = all.listIterator(all.size());
        while (li.hasPrevious()) {
            recentFirst.add(li.previous());
        }
        return recentFirst;
    }
}
