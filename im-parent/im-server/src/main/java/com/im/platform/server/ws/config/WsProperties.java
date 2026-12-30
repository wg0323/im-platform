package com.im.platform.server.ws.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * WebSocket 网关与投递配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "im.ws")
public class WsProperties {

    /**
     * Netty WebSocket 监听端口。
     */
    private int port;

    /**
     * WebSocket 握手路径。
     */
    private String path;

    /**
     * 实例标识，用于 consumer group 与在线状态。
     */
    private String instanceId;

    /**
     * 投递事件使用的 Redis Stream key。
     */
    private String streamKey;

    /**
     * Stream 近似裁剪长度。
     */
    private long streamMaxlen;

    /**
     * 连接读空闲断开秒数。
     */
    private int idleTimeoutSeconds;

    /**
     * 在线状态 key 的过期秒数。
     */
    private long presenceTtlSeconds;

    /**
     * XAUTOCLAIM 接管挂起消息的最小空闲秒数。
     */
    private long claimIdleSeconds;

    /**
     * 实例租约过期秒数，用于清理下线实例的消费组。
     */
    private int leaseTtlSeconds = 30;
}
