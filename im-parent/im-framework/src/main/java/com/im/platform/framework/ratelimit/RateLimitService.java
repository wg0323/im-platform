package com.im.platform.framework.ratelimit;

/**
 * 频率限制服务。
 */
public interface RateLimitService {

    /**
     * 校验当前用户在该作用域下是否超限。
     *
     * @param scope  作用域
     * @param userId 用户标识，未知可为 null
     */
    void check(String scope, String userId);
}
