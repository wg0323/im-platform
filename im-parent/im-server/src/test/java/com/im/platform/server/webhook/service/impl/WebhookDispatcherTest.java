package com.im.platform.server.webhook.service.impl;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Webhook 退避时间测试。
 */
class WebhookDispatcherTest {

    @Test
    void should_returnBackoffSchedule_when_failureCountIncreases() {
        assertEquals(1L, WebhookDispatcher.backoffSeconds(1));
        assertEquals(5L, WebhookDispatcher.backoffSeconds(2));
        assertEquals(30L, WebhookDispatcher.backoffSeconds(3));
        assertEquals(120L, WebhookDispatcher.backoffSeconds(4));
        assertEquals(600L, WebhookDispatcher.backoffSeconds(5));
    }

    @Test
    void should_clampBackoff_when_failureCountOutOfRange() {
        assertEquals(1L, WebhookDispatcher.backoffSeconds(0));
        assertEquals(600L, WebhookDispatcher.backoffSeconds(9));
    }
}
