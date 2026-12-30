package com.im.platform.framework.token;

/**
 * 设备令牌对。
 *
 * @param accessToken       访问令牌
 * @param accessExpiresIn   访问令牌有效秒数
 * @param refreshToken      刷新令牌
 * @param refreshExpiresIn  刷新令牌有效秒数
 */
public record TokenPair(String accessToken, long accessExpiresIn,
                        String refreshToken, long refreshExpiresIn) {
}
