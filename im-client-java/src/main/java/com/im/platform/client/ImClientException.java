package com.im.platform.client;

/**
 * 调用 IM Internal API 失败。
 */
public class ImClientException extends RuntimeException {

    private final int code;

    public ImClientException(int code, String message) {
        super(message);
        this.code = code;
    }

    public ImClientException(int code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public ImClientException(String message, Throwable cause) {
        super(message, cause);
        this.code = -1;
    }

    public int getCode() {
        return code;
    }
}
