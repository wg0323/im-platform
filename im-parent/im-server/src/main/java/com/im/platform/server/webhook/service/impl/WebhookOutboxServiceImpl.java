package com.im.platform.server.webhook.service.impl;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.im.platform.server.webhook.OutboxStatus;
import com.im.platform.server.webhook.config.WebhookProperties;
import com.im.platform.server.webhook.entity.OutboxEvent;
import com.im.platform.server.webhook.mapper.OutboxMapper;
import com.im.platform.server.webhook.service.WebhookOutboxService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Webhook 事件写入实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookOutboxServiceImpl implements WebhookOutboxService {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final OutboxMapper outboxMapper;
    private final ObjectMapper objectMapper;
    private final WebhookProperties properties;

    @Override
    public void enqueue(String eventType, Object data) {
        if (!properties.isEnabled() || !StringUtils.hasText(properties.getUrl())
                || !properties.getEvents().contains(eventType)) {
            return;
        }
        String eventId = UUID.randomUUID().toString().replace("-", "");
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", eventId);
        envelope.put("eventType", eventType);
        envelope.put("occurredAt", LocalDateTime.now().format(DATE_TIME));
        envelope.put("data", data);
        String payload;
        try {
            payload = objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException e) {
            log.error("Webhook 事件序列化失败: eventType={}", eventType, e);
            return;
        }
        OutboxEvent event = new OutboxEvent();
        event.setEventId(eventId);
        event.setEventType(eventType);
        event.setPayload(payload);
        event.setStatus(OutboxStatus.PENDING);
        event.setRetryCount(0);
        LocalDateTime now = LocalDateTime.now();
        event.setNextRetryAt(now);
        event.setCreateTime(now);
        outboxMapper.insert(event);
    }
}
