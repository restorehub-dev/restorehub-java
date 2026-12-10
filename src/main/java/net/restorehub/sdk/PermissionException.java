package net.restorehub.sdk;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;

/** HTTP 403: missing scope or not your resource. Surface {@link #requiredScope()} to the user. */
public class PermissionException extends ApiException {
    public PermissionException(int status, String message, String code, JsonNode body, Duration retryAfter) {
        super(status, message, code, body, retryAfter);
    }

    /** {@code details.requiredScope} (or top-level {@code requiredScope}), or null. */
    public String requiredScope() {
        String s = details() == null ? null : text(details(), "requiredScope");
        return s != null ? s : text(body(), "requiredScope");
    }
}
