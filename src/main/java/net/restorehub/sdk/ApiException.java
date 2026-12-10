package net.restorehub.sdk;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;

/**
 * A non-2xx API response. Body follows {@code { "error", "code"?, "details"? }}; see the subclasses for
 * status-specific types.
 */
public class ApiException extends RestoreHubException {
    private final int status;
    private final String code;
    private final JsonNode body;
    private final Duration retryAfter;

    public ApiException(int status, String message, String code, JsonNode body, Duration retryAfter) {
        super("HTTP " + status + (code != null ? " " + code : "") + ": " + message);
        this.status = status;
        this.code = code;
        this.body = body;
        this.retryAfter = retryAfter;
    }

    public int status() { return status; }
    /** Machine-readable {@code code}, or null. */
    public String code() { return code; }
    /** Raw response body (may be a NullNode). */
    public JsonNode body() { return body; }
    /** {@code details} object from the envelope, or null. */
    public JsonNode details() { return body == null ? null : body.get("details"); }
    /** From the Retry-After header or the body's {@code retryAfter}, or null. */
    public Duration retryAfter() { return retryAfter; }

    static ApiException from(int status, JsonNode body, String retryAfterHeader) {
        String msg = text(body, "error");
        if (msg == null) msg = body != null && body.isTextual() ? body.asText() : "Request failed";
        String code = text(body, "code");
        Duration ra = parseSeconds(retryAfterHeader);
        if (ra == null && body != null && body.hasNonNull("retryAfter")) ra = Duration.ofSeconds(body.get("retryAfter").asLong());
        if ((status == 403 || status == 429) && code != null && (body.hasNonNull("upgradeUrl") || body.hasNonNull("plan"))) {
            return new PlanLimitException(status, msg, code, body, ra);
        }
        return switch (status) {
            case 400 -> new ValidationException(status, msg, code, body, ra);
            case 401 -> new AuthenticationException(status, msg, code, body, ra);
            case 403 -> new PermissionException(status, msg, code, body, ra);
            case 404 -> new NotFoundException(status, msg, code, body, ra);
            case 409 -> new ConflictException(status, msg, code, body, ra);
            case 429 -> new RateLimitException(status, msg, code, body, ra);
            default -> status >= 500 ? new ServerException(status, msg, code, body, ra) : new ApiException(status, msg, code, body, ra);
        };
    }

    static String text(JsonNode n, String field) {
        return n != null && n.hasNonNull(field) ? n.get(field).asText() : null;
    }

    private static Duration parseSeconds(String v) {
        if (v == null) return null;
        try {
            return Duration.ofMillis((long) (Double.parseDouble(v.trim()) * 1000));
        } catch (NumberFormatException e) {
            return null; // HTTP-date form is not used by the API
        }
    }
}
