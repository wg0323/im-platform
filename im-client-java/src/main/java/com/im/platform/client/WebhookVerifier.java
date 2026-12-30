package com.im.platform.client;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Webhook 报文校验：时间戳偏差不超过 5 分钟且 HMAC 签名一致。
 */
public final class WebhookVerifier {

    private static final long MAX_SKEW_MILLIS = 5L * 60L * 1000L;
    private static final String HMAC_ALGORITHM = "HmacSHA256";

    private WebhookVerifier() {
    }

    /**
     * 校验签名与时间戳。
     *
     * @param secret    共享密钥
     * @param timestamp 请求头 X-IM-Timestamp
     * @param signature 请求头 X-IM-Signature
     * @param rawBody   原始请求体
     * @return true 表示校验通过
     */
    public static boolean verify(String secret, String timestamp, String signature, String rawBody) {
        if (secret == null || timestamp == null || signature == null || rawBody == null) {
            return false;
        }
        long ts;
        try {
            ts = Long.parseLong(timestamp);
        } catch (NumberFormatException e) {
            return false;
        }
        if (Math.abs(System.currentTimeMillis() - ts) > MAX_SKEW_MILLIS) {
            return false;
        }
        String expected = sign(secret, timestamp, rawBody);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                signature.toLowerCase().getBytes(StandardCharsets.UTF_8));
    }

    private static String sign(String secret, String timestamp, String body) {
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
