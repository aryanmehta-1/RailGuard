package service;

import exception.RailGuardException;
import java.util.List;
import model.Booking;
import model.Refund;

public interface CancellationOperations {
    Refund cancelTicket(String pnr, String passengerId) throws RailGuardException;
    double calculateRefund(Booking booking, String today);
    List<Refund> getRefundHistory(String passengerId);
}
