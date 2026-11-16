package exception;

/**
 * Checked exception representing domain and business-rule failures in RailGuard
 * (e.g., train full, invalid PNR, unauthorized admin action, file I/O failure).
 */
public class RailGuardException extends Exception {

    private final String errorCode;

    public RailGuardException(String message) {
        super(message);
        this.errorCode = "RG_ERROR";
    }

    public RailGuardException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public RailGuardException(String message, Throwable cause) {
        super(message, cause);
        this.errorCode = "RG_ERROR";
    }

    public String getErrorCode() {
        return errorCode;
    }
}
