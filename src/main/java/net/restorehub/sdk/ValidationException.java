package net.restorehub.sdk;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;

/** HTTP 400 validation error; see issues(). */
public class ValidationException extends ApiException {
    public ValidationException(int status, String message, String code, JsonNode body, Duration retryAfter) {
        super(status, message, code, body, retryAfter);
    }

    /** {@code details.issues}, or null. */
    public JsonNode issues() { return details() == null ? null : details().get("issues"); }
}
