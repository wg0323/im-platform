package com.im.platform.framework.token;

import lombok.Getter;

/**
 * 令牌校验异常。
 */
@Getter
public class TokenException extends RuntimeException {

    private final TokenFailure failure;

    public TokenException(TokenFailure failure, String message) {
        super(message);
        this.failure = failure;
    }
}
