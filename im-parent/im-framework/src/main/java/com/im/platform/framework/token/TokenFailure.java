package com.im.platform.framework.token;

/**
 * 令牌校验失败原因。
 */
public enum TokenFailure {

    /**
     * 令牌格式、签名或有效期不合法。
     */
    TOKEN_INVALID,

    /**
     * 设备会话已撤销、被重放或用户级令牌版本已失效。
     */
    SESSION_REVOKED
}
