package com.im.platform.server.webhook.service;

import com.im.platform.server.webhook.mapper.OutboxMapper;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Webhook 指标。
 */
@Component
@RequiredArgsConstructor
public class WebhookMetrics {

    private static final String METRIC_PENDING = "im.webhook.outbox.pending";
    private static final String METRIC_SEND = "im.webhook.send";
    private static final String TAG_RESULT = "result";

    private final MeterRegistry meterRegistry;
    private final OutboxMapper outboxMapper;
    private final AtomicLong pending = new AtomicLong();

    @PostConstruct
    public void registerGauge() {
        Gauge.builder(METRIC_PENDING, pending, AtomicLong::doubleValue)
                .description("待投递或重试中的 Webhook 事件数")
                .register(meterRegistry);
    }

    @Scheduled(fixedDelayString = "${im.webhook.metrics-interval-ms:15000}")
    public void samplePending() {
        pending.set(outboxMapper.countPending());
    }

    /**
     * 记录一次投递结果。
     *
     * @param success 是否成功
     */
    public void recordSend(boolean success) {
        meterRegistry.counter(METRIC_SEND, TAG_RESULT, success ? "success" : "failure").increment();
    }
}
