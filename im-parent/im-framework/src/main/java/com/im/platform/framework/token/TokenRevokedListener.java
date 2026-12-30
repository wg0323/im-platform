package com.im.platform.framework.token;

/**
 * 令牌被撤销时的通知，供上层广播断连等动作。
 */
public interface TokenRevokedListener {

    /**
     * 用户令牌被撤销。
     *
     * @param userId IM 用户 ID
     */
    void onTokenRevoked(Long userId);
}
