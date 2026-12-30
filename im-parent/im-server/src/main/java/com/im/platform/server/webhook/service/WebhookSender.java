package com.im.platform.server.webhook.service;

/**
 * Webhook HTTP 投递。
 */
public interface WebhookSender {

    /**
     * 投递一条事件。
     *
     * @param eventId 事件 ID
     * @param body    原始请求体
     * @return true 表示接收端返回 2xx
     */
    boolean send(String eventId, String body);
}
