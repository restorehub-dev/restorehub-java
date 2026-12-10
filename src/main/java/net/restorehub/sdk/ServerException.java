package net.restorehub.sdk;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;

/** HTTP 5xx transient server error. */
public class ServerException extends ApiException {
    public ServerException(int status, String message, String code, JsonNode body, Duration retryAfter) {
        super(status, message, code, body, retryAfter);
    }
}
