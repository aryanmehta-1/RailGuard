package util;

import exception.RailGuardException;
import model.SeatInventory;
import service.BookingService;

/**
 * Demonstrates Java Multithreading (Runnable, Thread, sleep, join, synchronized)
 * by simulating 3 passengers booking seats concurrently without double-booking.
 */
public class BookingSimulation {

    private static class PassengerTask implements Runnable {
        private final String passengerName;
        private final SeatInventory demoInventory;
        private final BookingService bookingService;

        PassengerTask(String passengerName, SeatInventory demoInventory, BookingService bookingService) {
            this.passengerName = passengerName;
            this.demoInventory = demoInventory;
            this.bookingService = bookingService;
        }

        @Override
        public void run() {
            String threadName = Thread.currentThread().getName();
            try {
                Thread.sleep(60); // simulate network / form submission delay
                String result = bookingService.bookDemoSeatSynchronized(demoInventory, passengerName);
                System.out.println(" [" + threadName + "] " + passengerName + " -> " + result);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public static void runDemo(BookingService bookingService) throws RailGuardException {
        System.out.println("\n--- MULTITHREADING CONCURRENT BOOKING DEMO ---");
        System.out.println(" Simulating 3 passengers racing for 2 confirmed seats + 1 RAC slot...");

        SeatInventory demoCoach = new SeatInventory("12951", Validator.today(), "3A", 1, 2, 1, 1);

        Thread t1 = new Thread(new PassengerTask("Aarav", demoCoach, bookingService), "BookingThread-1");
        Thread t2 = new Thread(new PassengerTask("Priya", demoCoach, bookingService), "BookingThread-2");
        Thread t3 = new Thread(new PassengerTask("Rohan", demoCoach, bookingService), "BookingThread-3");

        t1.setPriority(Thread.MAX_PRIORITY);
        System.out.println(" Thread states before start: " + t1.getName() + "=" + t1.getState());

        t1.start();
        t2.start();
        t3.start();

        try {
            t1.join();
            t2.join();
            t3.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        System.out.println(" Thread states after join : " + t1.getName() + "=" + t1.getState());
        System.out.println(" Free seats remaining     : " + demoCoach.countFree() + " (No race condition / double booking!)");
    }
}