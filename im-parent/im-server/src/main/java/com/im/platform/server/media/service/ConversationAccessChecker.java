package com.im.platform.server.media.service;

/**
 * 会话成员校验，供媒体判权使用，由 chat 模块实现。
 */
public interface ConversationAccessChecker {

    /**
     * 判断用户是否为会话成员。
     *
     * @param userId         用户 ID
     * @param conversationId 会话 ID
     * @return true 表示是成员
     */
    boolean isMember(Long userId, Long conversationId);
}
