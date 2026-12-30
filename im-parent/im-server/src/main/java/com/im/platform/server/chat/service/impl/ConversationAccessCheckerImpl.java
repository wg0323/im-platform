package com.im.platform.server.chat.service.impl;

import com.im.platform.server.chat.service.ConversationService;
import com.im.platform.server.media.service.ConversationAccessChecker;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 会话成员校验实现，供媒体判权使用。
 */
@Component
@RequiredArgsConstructor
public class ConversationAccessCheckerImpl implements ConversationAccessChecker {

    private final ConversationService conversationService;

    @Override
    public boolean isMember(Long userId, Long conversationId) {
        return userId != null && conversationId != null
                && conversationService.getMember(conversationId, userId) != null;
    }
}
