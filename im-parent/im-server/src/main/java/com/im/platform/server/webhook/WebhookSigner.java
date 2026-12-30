package com.im.platform.server.webhook;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

/**
 * Webhook 签名工具：HMAC-SHA256(secret, timestamp + "." + 原始请求体)。
 */
public final class WebhookSigner {

    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private WebhookSigner() {
    }

    /**
     * 计算十六进制签名。
     *
     * @param secret    签名密钥
     * @param timestamp 时间戳字符串
     * @param body      原始请求体
     * @return 十六进制签名
     */
    public static String sign(String secret, String timestamp, String body) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] digest = mac.doFinal((timestamp + "." + body).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HMAC 算法不可用", e);
        }
    }
}
