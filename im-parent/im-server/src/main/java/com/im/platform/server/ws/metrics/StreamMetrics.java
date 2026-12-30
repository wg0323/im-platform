package com.im.platform.server.ws.metrics;

import com.im.platform.server.ws.config.WsProperties;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.stream.StreamInfo;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Redis Stream 投递指标采样：XLEN 与各消费组 pending。
 * 当前 Redis 6.2 的 XINFO GROUPS 不返回 lag，Spring Data Redis 3.5 的 XInfoGroup 也未暴露该字段，
 * 因此暂不产生 lag 指标；升级 Redis 7+ 并补充客户端能力后再接入。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StreamMetrics {

    private static final String METRIC_STREAM_LENGTH = "im.redis.stream.length";
    private static final String METRIC_GROUP_PENDING = "im.redis.stream.group.pending";
    private static final String TAG_STREAM = "stream";
    private static final String TAG_GROUP = "group";

    private final StringRedisTemplate redisTemplate;
    private final WsProperties properties;
    private final MeterRegistry meterRegistry;
    private final AtomicLong streamLength = new AtomicLong();
    private final ConcurrentMap<String, AtomicLong> groupPending = new ConcurrentHashMap<>();

    /**
     * 注册 Stream 长度仪表。
     */
    @PostConstruct
    public void registerGauges() {
        Gauge.builder(METRIC_STREAM_LENGTH, streamLength, AtomicLong::doubleValue)
                .description("投递 Stream 长度（XLEN）")
                .tags(TAG_STREAM, properties.getStreamKey())
                .register(meterRegistry);
    }

    /**
     * 定时采样 Stream 长度和消费组 pending。
     */
    @Scheduled(initialDelayString = "${im.observability.stream-sample-interval-ms:15000}",
            fixedDelayString = "${im.observability.stream-sample-interval-ms:15000}")
    public void sample() {
        String streamKey = properties.getStreamKey();
        try {
            StreamSnapshot snapshot = readSnapshot(streamKey);
            streamLength.set(snapshot.length);
            snapshot.pending.forEach((group, pending) ->
                    groupPending.computeIfAbsent(group, this::registerPendingGauge).set(pending));
            groupPending.forEach((group, value) -> {
                if (!snapshot.pending.containsKey(group)) {
                    value.set(0L);
                }
            });
        } catch (RuntimeException e) {
            log.warn("Redis Stream 指标采样失败: stream={}", streamKey, e);
        }
    }

    private StreamSnapshot readSnapshot(String streamKey) {
        StreamSnapshot snapshot = new StreamSnapshot();
        Long length = redisTemplate.opsForStream().size(streamKey);
        snapshot.length = length == null ? 0L : length;
        try {
            StreamInfo.XInfoGroups groups = redisTemplate.opsForStream().groups(streamKey);
            if (groups == null) {
                return snapshot;
            }
            for (StreamInfo.XInfoGroup group : groups) {
                if (group.groupName() != null) {
                    Long pending = group.pendingCount();
                    snapshot.pending.put(group.groupName(), pending == null ? 0L : pending);
                }
            }
        } catch (RuntimeException e) {
            log.debug("读取 Stream 消费组 pending 失败: stream={}", streamKey, e);
        }
        return snapshot;
    }

    private AtomicLong registerPendingGauge(String group) {
        AtomicLong value = new AtomicLong();
        Gauge.builder(METRIC_GROUP_PENDING, value, AtomicLong::doubleValue)
                .description("消费组待确认消息数（XPENDING 口径）")
                .tags(TAG_STREAM, properties.getStreamKey(), TAG_GROUP, group)
                .register(meterRegistry);
        return value;
    }

    static final class StreamSnapshot {

        long length;
        final Map<String, Long> pending = new LinkedHashMap<>();
    }
}
