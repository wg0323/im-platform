package com.im.platform.server.ws.service.impl;

import com.im.platform.framework.token.TokenRevokedListener;
import com.im.platform.server.ws.service.WsEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 令牌撤销监听：广播 session.revoked 事件，由各实例断开该用户连接。
 */
@Component
@RequiredArgsConstructor
public class WsTokenRevokedListener implements TokenRevokedListener {

    private final WsEventPublisher eventPublisher;

    @Override
    public void onTokenRevoked(Long userId) {
        eventPublisher.publishSessionRevoked(userId);
    }
}
