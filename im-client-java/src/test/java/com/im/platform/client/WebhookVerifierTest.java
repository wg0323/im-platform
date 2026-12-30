package com.im.platform.client;

import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Webhook 验签测试。
 */
class WebhookVerifierTest {

    private static final String SECRET = "test-secret";
    private static final String BODY = "{\"eventId\":\"e1\",\"eventType\":\"user.created\",\"data\":{}}";

    @Test
    void should_pass_when_signatureAndTimestampValid() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        assertTrue(WebhookVerifier.verify(SECRET, timestamp, sign(timestamp, BODY), BODY));
    }

    @Test
    void should_fail_when_signatureTampered() {
        String timestamp = String.valueOf(System.currentTimeMillis());
        assertFalse(WebhookVerifier.verify(SECRET, timestamp, "deadbeef", BODY));
    }

    @Test
    void should_fail_when_timestampExpired() {
        String oldTimestamp = String.valueOf(System.currentTimeMillis() - 6 * 60 * 1000L);
        assertFalse(WebhookVerifier.verify(SECRET, oldTimestamp, sign(oldTimestamp, BODY), BODY));
    }

    private static String sign(String timestamp, String body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((timestamp + "." + body)
                    .getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
