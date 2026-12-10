package net.restorehub.sdk;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class WebhooksTest {
    static final String SECRET = "whsec_test";
    static final byte[] BODY = "{\"id\":\"evt_1\",\"type\":\"member.verified\",\"data\":{}}".getBytes(StandardCharsets.UTF_8);

    static String header(long t, byte[] body) {
        return "t=" + t + ",v1=" + Webhooks.sign(SECRET, Long.toString(t), body);
    }

    @Test
    void acceptsValidSignature() {
        long now = Instant.now().getEpochSecond();
        assertTrue(Webhooks.isValid(SECRET, BODY, header(now, BODY)));
        assertEquals("member.verified", Webhooks.constructEvent(SECRET, BODY, header(now, BODY)).get("type").asText());
    }

    @Test
    void knownVector() {
        // printf '1700000000.{}' | openssl dgst -sha256 -hmac whsec_test
        assertEquals("35495024f4ef3f94e5a93e22221544c4b75e9a42300cd965ab81cb85cd994e91",
                Webhooks.sign(SECRET, "1700000000", "{}".getBytes()));
    }

    @Test
    void rejectsTamperedBodyWrongSecretOldTimestampAndGarbage() {
        long now = Instant.now().getEpochSecond();
        byte[] tampered = "{\"id\":\"evt_2\"}".getBytes();
        assertFalse(Webhooks.isValid(SECRET, tampered, header(now, BODY)));
        assertFalse(Webhooks.isValid("other", BODY, header(now, BODY)));
        assertFalse(Webhooks.isValid(SECRET, BODY, header(now - 301, BODY)));
        assertFalse(Webhooks.isValid(SECRET, BODY, "garbage"));
        assertFalse(Webhooks.isValid(SECRET, BODY, null));
        assertThrows(WebhookVerificationException.class, () -> Webhooks.constructEvent(SECRET, tampered, header(now, BODY)));
    }
}
