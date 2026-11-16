package exception;

/**
 * Custom exception thrown when validation or booking rules fail.
 */
public class RailGuardException extends Exception {

    public RailGuardException(String message) {
        super(message);
    }
}