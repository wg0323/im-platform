package com.im.platform.server.webhook;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Webhook 签名测试。
 */
class WebhookSignerTest {

    private static final String SECRET = "test-secret";
    private static final String TIMESTAMP = "1700000000000";
    private static final String BODY = "{\"eventId\":\"e1\",\"eventType\":\"user.created\"}";
    private static final String EXPECTED =
            "dc7f57b8f7a94a7d243c0e580ad429526c1738b019dc2f3a7563d84be430ad56";

    @Test
    void should_matchHmacSha256_when_signTimestampDotBody() {
        assertEquals(EXPECTED, WebhookSigner.sign(SECRET, TIMESTAMP, BODY));
    }

    @Test
    void should_changeSignature_when_bodyChanges() {
        String other = WebhookSigner.sign(SECRET, TIMESTAMP, BODY + " ");
        org.junit.jupiter.api.Assertions.assertNotEquals(EXPECTED, other);
    }
}
