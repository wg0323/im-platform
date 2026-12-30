package com.im.platform.framework.ratelimit;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 频率限制配置，阈值按分钟计。
 */
@Data
@Component
@ConfigurationProperties(prefix = "im.rate-limit")
public class RateLimitProperties {

    /** 是否启用限流。 */
    private boolean enabled = true;

    /** 消息发送每分钟上限。 */
    private int messagePerMinute = 60;

    /** 好友申请每分钟上限。 */
    private int friendPerMinute = 20;

    /** 媒体上传每分钟上限。 */
    private int mediaPerMinute = 30;

    /**
     * 按作用域取阈值。
     *
     * @param scope 作用域
     * @return 每分钟上限
     */
    public int limitOf(String scope) {
        return switch (scope) {
            case RateLimitScope.MESSAGE_SEND -> messagePerMinute;
            case RateLimitScope.FRIEND_REQUEST -> friendPerMinute;
            case RateLimitScope.MEDIA_UPLOAD -> mediaPerMinute;
            default -> messagePerMinute;
        };
    }
}
