package net.restorehub.sdk;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;

/** HTTP 401 missing or invalid API key. Do not retry. */
public class AuthenticationException extends ApiException {
    public AuthenticationException(int status, String message, String code, JsonNode body, Duration retryAfter) {
        super(status, message, code, body, retryAfter);
    }
}
