package exception;

/**
 * Custom checked exception thrown when domain validation, routing, or booking rules fail.
 */
public class RailGuardException extends Exception {

    public RailGuardException(String message) {
        super(message);
    }
}