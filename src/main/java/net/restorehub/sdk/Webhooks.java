package net.restorehub.sdk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Verifies {@code X-RestoreHub-Signature: t=<unix>,v1=<hex>} where {@code v1 = HMAC-SHA256(secret, t + "." + rawBody)}.
 * Always verify the raw body bytes, before JSON parsing. Deliveries can repeat: de-duplicate on {@code id}.
 */
public final class Webhooks {
    public static final String SIGNATURE_HEADER = "X-RestoreHub-Signature";
    public static final String EVENT_HEADER = "X-RestoreHub-Event";
    public static final String DELIVERY_HEADER = "X-RestoreHub-Delivery";
    public static final Duration DEFAULT_TOLERANCE = Duration.ofSeconds(300);
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private Webhooks() {}

    public static boolean isValid(String secret, byte[] rawBody, String header) {
        return isValid(secret, rawBody, header, DEFAULT_TOLERANCE, Instant.now());
    }

    public static boolean isValid(String secret, byte[] rawBody, String header, Duration tolerance, Instant now) {
        try {
            verify(secret, rawBody, header, tolerance, now);
            return true;
        } catch (WebhookVerificationException e) {
            return false;
        }
    }

    /** Verifies the signature and returns the parsed envelope ({@code id, type, createdAt, serverId, data}). */
    public static JsonNode constructEvent(String secret, byte[] rawBody, String header) {
        verify(secret, rawBody, header, DEFAULT_TOLERANCE, Instant.now());
        try {
            return MAPPER.readTree(rawBody);
        } catch (IOException e) {
            throw new WebhookVerificationException("Body is not valid JSON");
        }
    }

    public static void verify(String secret, byte[] rawBody, String header, Duration tolerance, Instant now) {
        if (secret == null || secret.isEmpty()) throw new WebhookVerificationException("Missing webhook secret");
        if (header == null || rawBody == null) throw new WebhookVerificationException("Missing signature header or body");
        String t = null;
        String v1 = null;
        for (String part : header.split(",")) {
            int eq = part.indexOf('=');
            if (eq < 0) continue;
            String k = part.substring(0, eq).trim();
            String v = part.substring(eq + 1).trim();
            if (k.equals("t")) t = v;
            else if (k.equals("v1")) v1 = v;
        }
        if (t == null || v1 == null) throw new WebhookVerificationException("Malformed signature header");
        long ts;
        try {
            ts = Long.parseLong(t);
        } catch (NumberFormatException e) {
            throw new WebhookVerificationException("Malformed timestamp");
        }
        if (Math.abs(now.getEpochSecond() - ts) > tolerance.toSeconds()) {
            throw new WebhookVerificationException("Timestamp outside tolerance");
        }
        byte[] expected = sign(secret, t, rawBody).getBytes(StandardCharsets.US_ASCII);
        if (!MessageDigest.isEqual(expected, v1.toLowerCase().getBytes(StandardCharsets.US_ASCII))) {
            throw new WebhookVerificationException("Signature mismatch");
        }
    }

    /** Hex HMAC-SHA256 of {@code t + "." + rawBody}. */
    public static String sign(String secret, String t, byte[] rawBody) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((t + ".").getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(mac.doFinal(rawBody));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
