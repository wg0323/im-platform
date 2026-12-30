package com.im.platform.server.webhook.service;

/**
 * Webhook 事件写入。
 */
public interface WebhookOutboxService {

    /**
     * 在当前事务内写入一条待投递事件；未启用或未订阅时忽略。
     *
     * @param eventType 事件类型
     * @param data      事件数据
     */
    void enqueue(String eventType, Object data);
}
