package net.restorehub.sdk;

/** Base class for every SDK error (network failures, serialization, API errors). */
public class RestoreHubException extends RuntimeException {
    public RestoreHubException(String message) {
        super(message);
    }

    public RestoreHubException(String message, Throwable cause) {
        super(message, cause);
    }
}
