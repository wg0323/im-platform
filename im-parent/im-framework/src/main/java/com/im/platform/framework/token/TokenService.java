package com.im.platform.framework.token;

import com.im.platform.framework.security.AuthPrincipal;

/**
 * 令牌签发、校验与撤销。
 */
public interface TokenService {

    /**
     * 为设备签发令牌；同一三元组复用同一设备会话并轮换刷新令牌。
     *
     * @param userId     IM 用户 ID
     * @param clientType 客户端类型
     * @param deviceId   设备标识
     * @return 令牌对
     */
    TokenPair issueForDevice(Long userId, String clientType, String deviceId);

    /**
     * 使用刷新令牌换新令牌对。
     *
     * @param refreshToken 刷新令牌
     * @return 新令牌对
     */
    TokenPair refresh(String refreshToken);

    /**
     * 校验访问令牌。
     *
     * @param accessToken 访问令牌
     * @return 已认证用户主体
     */
    AuthPrincipal verifyAccess(String accessToken);

    /**
     * 登出当前设备会话。
     *
     * @param principal 当前用户主体
     */
    void logout(AuthPrincipal principal);

    /**
     * 撤销用户全部令牌。
     *
     * @param userId IM 用户 ID
     */
    void revokeAll(Long userId);

    /**
     * 撤销指定设备会话。
     *
     * @param userId       IM 用户 ID
     * @param clientType   客户端类型
     * @param deviceId     设备标识
     */
    void revokeDevice(Long userId, String clientType, String deviceId);

    /**
     * 按设备标识撤销该设备上的全部会话。
     *
     * @param deviceId 设备标识
     */
    void revokeByDeviceId(String deviceId);
}
