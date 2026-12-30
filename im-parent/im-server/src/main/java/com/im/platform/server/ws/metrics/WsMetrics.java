package com.im.platform.server.ws.metrics;

import com.im.platform.server.ws.registry.ChannelRegistry;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * WS 连接与握手指标。
 */
@Component
@RequiredArgsConstructor
public class WsMetrics {

    private static final String METRIC_CONNECTIONS_ACTIVE = "im.ws.connections.active";
    private static final String METRIC_HANDSHAKES = "im.ws.handshakes";
    private static final String TAG_RESULT = "result";
    private static final String TAG_REASON = "reason";
    private static final String RESULT_SUCCESS = "success";
    private static final String RESULT_FAILURE = "failure";
    private static final String REASON_NONE = "none";

    public static final String REASON_MISSING_TOKEN = "missing_token";
    public static final String REASON_CLIENT_MISMATCH = "client_mismatch";
    public static final String REASON_TOKEN_INVALID = "token_invalid";
    public static final String REASON_SESSION_REVOKED = "session_revoked";
    public static final String REASON_DEPENDENCY_UNAVAILABLE = "dependency_unavailable";

    private final MeterRegistry meterRegistry;
    private final ChannelRegistry channelRegistry;

    /**
     * 注册当前实例活跃连接数仪表。
     */
    @PostConstruct
    public void registerGauges() {
        Gauge.builder(METRIC_CONNECTIONS_ACTIVE, channelRegistry, ChannelRegistry::localConnectionCount)
                .description("本实例当前活跃的 WebSocket 连接数")
                .register(meterRegistry);
    }

    /**
     * 记录一次 WebSocket 握手成功。
     */
    public void recordHandshakeSuccess() {
        meterRegistry.counter(METRIC_HANDSHAKES, TAG_RESULT, RESULT_SUCCESS, TAG_REASON, REASON_NONE)
                .increment();
    }

    /**
     * 记录一次 WebSocket 握手失败。
     *
     * @param reason 失败原因
     */
    public void recordHandshakeFailure(String reason) {
        meterRegistry.counter(METRIC_HANDSHAKES,
                        TAG_RESULT, RESULT_FAILURE,
                        TAG_REASON, reason == null ? "unknown" : reason)
                .increment();
    }
}
