package net.restorehub.sdk;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Duration;

/**
 * 403/429 plan or limit gate ({@code PLAN_READ_ONLY}, {@code FEATURE_NOT_AVAILABLE}, {@code MAX_*_REACHED},
 * {@code RATE_LIMITED}, {@code COOLDOWN_ACTIVE}, {@code PULL_COOLDOWN_ACTIVE}). Show {@link #upgradeUrl()} to
 * the user; plan gates should not be retried.
 */
public class PlanLimitException extends ApiException {
    public PlanLimitException(int status, String message, String code, JsonNode body, Duration retryAfter) {
        super(status, message, code, body, retryAfter);
    }

    public String plan() { return text(body(), "plan"); }
    public String planSource() { return text(body(), "planSource"); }
    public String requiredPlan() { return text(body(), "requiredPlan"); }
    public String upgradeUrl() { return text(body(), "upgradeUrl"); }
    /** {@code limit.name}, e.g. {@code maxServers}, or null. */
    public String limitName() { return text(body().path("limit"), "name"); }
    /** {@code limit.value}, or null. */
    public Long limitValue() { return num(body().path("limit").get("value")); }
    /** {@code limit.current}, or null. */
    public Long limitCurrent() { return num(body().path("limit").get("current")); }
    /** {@code cooldownRemainingMs} on pull cooldowns, or null. */
    public Long cooldownRemainingMs() { return num(body().get("cooldownRemainingMs")); }

    private static Long num(JsonNode n) {
        return n == null || n.isNull() || n.isMissingNode() ? null : n.asLong();
    }
}
