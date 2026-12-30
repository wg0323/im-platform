package com.im.platform.server.ws.stream;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Component;

/**
 * 死消费组清理指标。
 */
@Component
public class DeadGroupMetrics {

    private static final String METRIC_DESTROYED = "im.ws.dead.groups.destroyed";

    private final Counter destroyedCounter;

    public DeadGroupMetrics(MeterRegistry meterRegistry) {
        this.destroyedCounter = Counter.builder(METRIC_DESTROYED)
                .description("被清理的下线实例消费组数量")
                .register(meterRegistry);
    }

    /**
     * 记录一次消费组销毁。
     */
    public void recordDestroyed() {
        destroyedCounter.increment();
    }
}
