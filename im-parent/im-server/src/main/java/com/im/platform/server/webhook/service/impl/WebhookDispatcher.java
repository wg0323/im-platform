package com.im.platform.server.webhook.service.impl;

import com.im.platform.server.webhook.OutboxStatus;
import com.im.platform.server.webhook.config.WebhookProperties;
import com.im.platform.server.webhook.entity.OutboxEvent;
import com.im.platform.server.webhook.mapper.OutboxMapper;
import com.im.platform.server.webhook.service.WebhookSender;
import com.im.platform.server.webhook.service.WebhookMetrics;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Webhook 投递调度：多实例通过 FOR UPDATE SKIP LOCKED 领取，不重复投递。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class WebhookDispatcher {

    private static final long[] BACKOFF_SECONDS = {1L, 5L, 30L, 120L, 600L};

    private final OutboxMapper outboxMapper;
    private final WebhookSender webhookSender;
    private final WebhookProperties properties;
    private final WebhookMetrics webhookMetrics;
    private final TransactionTemplate transactionTemplate;

    @Scheduled(fixedDelayString = "${im.webhook.dispatch-interval-ms:2000}")
    public void dispatch() {
        List<OutboxEvent> batch = claimBatch();
        if (batch == null || batch.isEmpty()) {
            return;
        }
        for (OutboxEvent event : batch) {
            deliver(event);
        }
    }

    @Scheduled(fixedDelayString = "${im.webhook.cleanup-interval-ms:3600000}")
    public void cleanup() {
        LocalDateTime before = LocalDateTime.now().minusDays(properties.getRetentionDays());
        int deleted = outboxMapper.deleteSentBefore(before);
        if (deleted > 0) {
            log.info("清理已发送 Webhook 事件: count={}", deleted);
        }
    }

    private List<OutboxEvent> claimBatch() {
        return transactionTemplate.execute(status -> {
            List<OutboxEvent> rows = outboxMapper.claimBatch(properties.getBatchSize());
            for (OutboxEvent row : rows) {
                outboxMapper.updateStatus(row.getId(), OutboxStatus.SENDING);
            }
            return rows;
        });
    }

    private void deliver(OutboxEvent event) {
        boolean success;
        try {
            success = webhookSender.send(event.getEventId(), event.getPayload());
        } catch (RuntimeException e) {
            log.warn("Webhook 投递异常: eventId={}", event.getEventId(), e);
            success = false;
        }
        if (success) {
            outboxMapper.updateStatus(event.getId(), OutboxStatus.SENT);
            webhookMetrics.recordSend(true);
            return;
        }
        webhookMetrics.recordSend(false);
        int failures = event.getRetryCount() + 1;
        LocalDateTime now = LocalDateTime.now();
        if (failures >= properties.getMaxRetry()) {
            outboxMapper.updateRetry(event.getId(), OutboxStatus.FAILED, failures, now);
            log.error("Webhook 投递达到最大重试次数，标记 FAILED: eventId={}, eventType={}",
                    event.getEventId(), event.getEventType());
            return;
        }
        LocalDateTime nextRetryAt = now.plusSeconds(backoffSeconds(failures));
        outboxMapper.updateRetry(event.getId(), OutboxStatus.RETRY, failures, nextRetryAt);
    }

    static long backoffSeconds(int failures) {
        int index = Math.min(Math.max(failures, 1), BACKOFF_SECONDS.length) - 1;
        return BACKOFF_SECONDS[index];
    }
}
