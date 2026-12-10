package net.restorehub.sdk;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;

/** HTTP 409 conflict; re-fetch state. */
public class ConflictException extends ApiException {
    public ConflictException(int status, String message, String code, JsonNode body, Duration retryAfter) {
        super(status, message, code, body, retryAfter);
    }
}
