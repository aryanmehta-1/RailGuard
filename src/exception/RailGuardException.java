package exception;

/**
 * Custom exception for validation and business-rule errors in RailGuard.
 */
public class RailGuardException extends Exception {

    private final String errorCode;

    public RailGuardException(String message) {
        this("RG_ERROR", message);
    }

    public RailGuardException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}