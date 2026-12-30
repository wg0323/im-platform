package com.im.platform.framework.security;

/**
 * 已认证用户主体。
 *
 * @param userId     IM 用户 ID
 * @param clientType 客户端类型
 * @param deviceId   设备标识
 * @param sessionId  设备会话 ID
 */
public record AuthPrincipal(Long userId, String clientType, String deviceId, String sessionId) {
}
