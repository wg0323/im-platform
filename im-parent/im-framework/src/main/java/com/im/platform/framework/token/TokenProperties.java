package com.im.platform.framework.token;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Token 配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "im.token")
public class TokenProperties {

    /**
     * HMAC 签名密钥，不少于 32 字节。
     */
    private String secret = "";

    /**
     * access token 有效期。
     */
    private Duration accessTtl = Duration.ofMinutes(30);

    /**
     * refresh token 有效期（绝对有效期）。
     */
    private Duration refreshTtl = Duration.ofDays(7);

    /**
     * 旧 refresh token 轮换宽限期。
     */
    private Duration refreshGrace = Duration.ofSeconds(30);
}
