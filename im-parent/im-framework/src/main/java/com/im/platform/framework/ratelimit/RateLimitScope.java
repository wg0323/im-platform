package com.im.platform.framework.ratelimit;

/**
 * 限流作用域常量。
 */
public final class RateLimitScope {

    public static final String MESSAGE_SEND = "message.send";
    public static final String FRIEND_REQUEST = "friend.request";
    public static final String MEDIA_UPLOAD = "media.upload";

    private RateLimitScope() {
    }
}
