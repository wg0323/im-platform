package com.im.platform.server.webhook.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Webhook 配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "im.webhook")
public class WebhookProperties {

    /** 是否启用 Webhook。 */
    private boolean enabled = false;

    /** 接收端地址。 */
    private String url = "";

    /** HMAC 签名密钥。 */
    private String secret = "";

    /** 订阅事件类型，默认订阅关系与群组事件。 */
    private List<String> events = new ArrayList<>(List.of(
            "friend.requested", "friend.accepted", "friend.removed",
            "group.created", "group.updated", "group.member.joined",
            "group.member.left", "group.dissolved", "user.created", "user.deleted"));

    /** 单次投递超时。 */
    private Duration timeout = Duration.ofSeconds(5);

    /** 单批领取条数。 */
    private int batchSize = 50;

    /** 最大失败次数，超过后标记 FAILED。 */
    private int maxRetry = 5;

    /** 已发送记录保留天数。 */
    private int retentionDays = 7;
}
