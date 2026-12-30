package com.im.platform.server.webhook;

/**
 * Outbox 事件状态常量。
 */
public final class OutboxStatus {

    public static final String PENDING = "PENDING";
    public static final String SENDING = "SENDING";
    public static final String RETRY = "RETRY";
    public static final String SENT = "SENT";
    public static final String FAILED = "FAILED";

    private OutboxStatus() {
    }
}
