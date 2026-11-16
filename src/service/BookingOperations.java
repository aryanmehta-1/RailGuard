package service;

import exception.RailGuardException;
import java.util.List;
import model.Booking;
import model.Passenger;
import model.SeatInventory;

public interface BookingOperations {
    SeatInventory getOrCreateInventory(String trainNo, String journeyDate, String travelClass)
            throws RailGuardException;

    Booking bookTicket(
            String requestId,
            Passenger passenger,
            String trainNo,
            String journeyDate,
            String travelClass,
            String fromStation,
            String toStation,
            String travellerName,
            int age,
            String gender,
            String berthPreference) throws RailGuardException;

    Booking getBookingByPnr(String pnr) throws RailGuardException;
    List<Booking> getBookingHistory(String passengerId);
}
