package com.im.platform.server.ws.stream;

import com.im.platform.server.ws.config.WsProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * 网关实例租约：通过 Redis key 存活标识实例是否在线，供死消费组清理判断。
 */
@Component
@RequiredArgsConstructor
public class InstanceLease {

    private static final String LEASE_KEY_PREFIX = "im:ws:lease:";

    private final StringRedisTemplate redisTemplate;
    private final WsProperties properties;

    /**
     * 续租当前实例。
     */
    @Scheduled(fixedDelayString = "${im.ws.lease-renew-interval-ms:10000}")
    public void renew() {
        redisTemplate.opsForValue().set(LEASE_KEY_PREFIX + properties.getInstanceId(),
                String.valueOf(System.currentTimeMillis()),
                Duration.ofSeconds(properties.getLeaseTtlSeconds()));
    }

    /**
     * 判断实例租约是否仍有效。
     *
     * @param instanceId 实例标识
     * @return true 表示实例存活
     */
    public boolean isActive(String instanceId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(LEASE_KEY_PREFIX + instanceId));
    }
}
