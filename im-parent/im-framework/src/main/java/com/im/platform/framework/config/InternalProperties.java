package com.im.platform.framework.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Internal 接口配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "im.internal")
public class InternalProperties {

    /**
     * Internal 接口监听端口。
     */
    private int port = 18080;

    /**
     * Internal 接口鉴权令牌。
     */
    private String token = "";
}
