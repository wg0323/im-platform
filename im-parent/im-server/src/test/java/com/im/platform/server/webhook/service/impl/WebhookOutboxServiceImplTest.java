package com.im.platform.server.webhook.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.im.platform.server.webhook.config.WebhookProperties;
import com.im.platform.server.webhook.entity.OutboxEvent;
import com.im.platform.server.webhook.mapper.OutboxMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Webhook 事件写入测试。
 */
@ExtendWith(MockitoExtension.class)
class WebhookOutboxServiceImplTest {

    @Mock
    private OutboxMapper outboxMapper;

    private WebhookProperties properties;
    private WebhookOutboxServiceImpl service;

    @BeforeEach
    void setUp() {
        properties = new WebhookProperties();
        service = new WebhookOutboxServiceImpl(outboxMapper, new ObjectMapper(), properties);
    }

    @Test
    void should_skipInsert_when_webhookDisabled() {
        properties.setEnabled(false);
        properties.setUrl("http://127.0.0.1:19093/webhook");
        service.enqueue("user.created", Map.of("imUserId", 1L));
        verify(outboxMapper, never()).insert(any(OutboxEvent.class));
    }

    @Test
    void should_skipInsert_when_eventNotSubscribed() {
        properties.setEnabled(true);
        properties.setUrl("http://127.0.0.1:19093/webhook");
        service.enqueue("message.sent", Map.of("messageId", 1L));
        verify(outboxMapper, never()).insert(any(OutboxEvent.class));
    }

    @Test
    void should_insertPendingEvent_when_enabledAndSubscribed() {
        properties.setEnabled(true);
        properties.setUrl("http://127.0.0.1:19093/webhook");
        service.enqueue("user.created", Map.of("imUserId", 1L));
        ArgumentCaptor<OutboxEvent> captor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxMapper).insert(captor.capture());
        OutboxEvent event = captor.getValue();
        assertEquals("PENDING", event.getStatus());
        assertEquals(0, event.getRetryCount());
        assertEquals("user.created", event.getEventType());
        assertTrue(event.getPayload().contains("\"eventType\":\"user.created\""));
        assertTrue(event.getPayload().contains("\"imUserId\":1"));
    }
}
