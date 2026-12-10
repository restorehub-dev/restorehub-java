package net.restorehub.sdk;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;

/** HTTP 429 rate limit or cooldown. Honor retryAfter(). */
public class RateLimitException extends ApiException {
    public RateLimitException(int status, String message, String code, JsonNode body, Duration retryAfter) {
        super(status, message, code, body, retryAfter);
    }
}
