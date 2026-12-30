package com.im.platform.framework.token;

import com.im.platform.framework.security.AuthPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 令牌服务实现：JWT 访问令牌 + Redis 设备会话 + 刷新令牌轮换。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenServiceImpl implements TokenService {

    private static final String TOKEN_VERSION_KEY_PREFIX = "im:tokenver:";
    private static final String SESSION_KEY_PREFIX = "im:session:";
    private static final String DEVICE_SESSIONS_KEY_PREFIX = "im:device-sessions:";
    private static final String FIELD_USER_ID = "userId";
    private static final String FIELD_CLIENT_TYPE = "clientType";
    private static final String FIELD_DEVICE_ID = "deviceId";
    private static final String FIELD_REFRESH_HASH = "refreshHash";
    private static final String FIELD_PREV_REFRESH_HASH = "prevRefreshHash";
    private static final String FIELD_PREV_VALID_UNTIL = "prevValidUntil";
    private static final String FIELD_REVOKED = "revoked";
    private static final String FIELD_VERSION = "version";
    private static final String CLAIM_CLIENT_TYPE = "cid";
    private static final String CLAIM_DEVICE_ID = "did";
    private static final String CLAIM_SESSION_ID = "sid";
    private static final String CLAIM_VERSION = "ver";
    private static final int MIN_SECRET_BYTES = 32;
    private static final int RANDOM_TOKEN_BYTES = 32;
    private static final int SID_HEX_LENGTH = 32;
    private static final String TOKEN_SEPARATOR = ".";
    private static final String SID_SEED_SEPARATOR = "|";
    private static final String REVOKED_YES = "1";

    private final StringRedisTemplate redisTemplate;
    private final TokenProperties properties;
    private final List<TokenRevokedListener> revokedListeners;
    private final SecureRandom secureRandom = new SecureRandom();
    private SecretKey signKey;

    @PostConstruct
    void init() {
        byte[] secretBytes = properties.getSecret() == null
                ? new byte[0] : properties.getSecret().getBytes(StandardCharsets.UTF_8);
        if (secretBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("im.token.secret 长度不能少于 " + MIN_SECRET_BYTES + " 字节");
        }
        this.signKey = Keys.hmacShaKeyFor(secretBytes);
    }

    @Override
    public TokenPair issueForDevice(Long userId, String clientType, String deviceId) {
        String sessionId = buildSessionId(userId, clientType, deviceId);
        long version = currentVersion(userId);
        String secret = randomToken();
        long now = System.currentTimeMillis();

        Map<String, String> fields = new HashMap<>();
        fields.put(FIELD_USER_ID, String.valueOf(userId));
        fields.put(FIELD_CLIENT_TYPE, clientType);
        fields.put(FIELD_DEVICE_ID, deviceId);
        fields.put(FIELD_REFRESH_HASH, sha256Hex(secret));
        fields.put(FIELD_PREV_REFRESH_HASH, "");
        fields.put(FIELD_PREV_VALID_UNTIL, "0");
        fields.put(FIELD_REVOKED, "0");
        fields.put(FIELD_VERSION, String.valueOf(version));

        String sessionKey = SESSION_KEY_PREFIX + sessionId;
        redisTemplate.opsForHash().putAll(sessionKey, fields);
        redisTemplate.expire(sessionKey, properties.getRefreshTtl());
        String deviceKey = DEVICE_SESSIONS_KEY_PREFIX + deviceId;
        redisTemplate.opsForSet().add(deviceKey, sessionId);
        redisTemplate.expire(deviceKey, properties.getRefreshTtl());

        String accessToken = createAccessToken(userId, clientType, deviceId, sessionId, version, now);
        return new TokenPair(accessToken, properties.getAccessTtl().toSeconds(),
                sessionId + TOKEN_SEPARATOR + secret, properties.getRefreshTtl().toSeconds());
    }

    @Override
    public TokenPair refresh(String refreshToken) {
        int separatorIndex = refreshToken == null ? -1 : refreshToken.indexOf(TOKEN_SEPARATOR);
        if (separatorIndex <= 0 || separatorIndex == refreshToken.length() - 1) {
            throw new TokenException(TokenFailure.TOKEN_INVALID, "刷新令牌无效");
        }
        String sessionId = refreshToken.substring(0, separatorIndex);
        String secret = refreshToken.substring(separatorIndex + 1);
        String sessionKey = SESSION_KEY_PREFIX + sessionId;
        Map<Object, Object> session = redisTemplate.opsForHash().entries(sessionKey);
        if (session.isEmpty() || REVOKED_YES.equals(stringValue(session.get(FIELD_REVOKED)))) {
            throw new TokenException(TokenFailure.SESSION_REVOKED, "会话已失效，请重新登录");
        }
        Long userId = parseLong(session.get(FIELD_USER_ID));
        if (userId == null) {
            throw new TokenException(TokenFailure.TOKEN_INVALID, "刷新令牌无效");
        }
        long version = parseLongOrZero(session.get(FIELD_VERSION));
        if (version != currentVersion(userId)) {
            removeSession(sessionId);
            throw new TokenException(TokenFailure.SESSION_REVOKED, "会话已失效，请重新登录");
        }
        String currentHash = stringValue(session.get(FIELD_REFRESH_HASH));
        String presentedHash = sha256Hex(secret);
        long now = System.currentTimeMillis();
        if (!presentedHash.equals(currentHash)) {
            long prevValidUntil = parseLongOrZero(session.get(FIELD_PREV_VALID_UNTIL));
            boolean inGrace = presentedHash.equals(stringValue(session.get(FIELD_PREV_REFRESH_HASH)))
                    && now <= prevValidUntil;
            if (!inGrace) {
                removeSession(sessionId);
                notifyRevoked(userId);
                throw new TokenException(TokenFailure.SESSION_REVOKED, "刷新令牌已失效，请重新登录");
            }
        }

        String newSecret = randomToken();
        redisTemplate.opsForHash().put(sessionKey, FIELD_PREV_REFRESH_HASH, currentHash);
        redisTemplate.opsForHash().put(sessionKey, FIELD_PREV_VALID_UNTIL,
                String.valueOf(now + properties.getRefreshGrace().toMillis()));
        redisTemplate.opsForHash().put(sessionKey, FIELD_REFRESH_HASH, sha256Hex(newSecret));

        String clientType = stringValue(session.get(FIELD_CLIENT_TYPE));
        String deviceId = stringValue(session.get(FIELD_DEVICE_ID));
        Long remainingTtl = redisTemplate.getExpire(sessionKey, TimeUnit.SECONDS);
        long refreshExpiresIn = remainingTtl == null || remainingTtl <= 0
                ? properties.getRefreshTtl().toSeconds() : remainingTtl;
        String accessToken = createAccessToken(userId, clientType, deviceId, sessionId, version, now);
        return new TokenPair(accessToken, properties.getAccessTtl().toSeconds(),
                sessionId + TOKEN_SEPARATOR + newSecret, refreshExpiresIn);
    }

    @Override
    public AuthPrincipal verifyAccess(String accessToken) {
        Claims claims;
        try {
            claims = Jwts.parser().verifyWith(signKey).build()
                    .parseSignedClaims(accessToken).getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            throw new TokenException(TokenFailure.TOKEN_INVALID, "令牌无效或已过期");
        }
        Long userId = parseLong(claims.getSubject());
        String clientType = claims.get(CLAIM_CLIENT_TYPE, String.class);
        String deviceId = claims.get(CLAIM_DEVICE_ID, String.class);
        String sessionId = claims.get(CLAIM_SESSION_ID, String.class);
        Number version = claims.get(CLAIM_VERSION, Number.class);
        if (userId == null || clientType == null || deviceId == null
                || sessionId == null || version == null) {
            throw new TokenException(TokenFailure.TOKEN_INVALID, "令牌无效或已过期");
        }
        if (version.longValue() != currentVersion(userId)) {
            throw new TokenException(TokenFailure.SESSION_REVOKED, "会话已失效，请重新登录");
        }
        Map<Object, Object> session = redisTemplate.opsForHash()
                .entries(SESSION_KEY_PREFIX + sessionId);
        if (session.isEmpty() || REVOKED_YES.equals(stringValue(session.get(FIELD_REVOKED)))
                || !String.valueOf(userId).equals(stringValue(session.get(FIELD_USER_ID)))) {
            throw new TokenException(TokenFailure.SESSION_REVOKED, "会话已失效，请重新登录");
        }
        return new AuthPrincipal(userId, clientType, deviceId, sessionId);
    }

    @Override
    public void logout(AuthPrincipal principal) {
        removeSession(principal.sessionId());
        notifyRevoked(principal.userId());
    }

    @Override
    public void revokeAll(Long userId) {
        redisTemplate.opsForValue().increment(TOKEN_VERSION_KEY_PREFIX + userId);
        notifyRevoked(userId);
    }

    @Override
    public void revokeDevice(Long userId, String clientType, String deviceId) {
        removeSession(buildSessionId(userId, clientType, deviceId));
        notifyRevoked(userId);
    }

    @Override
    public void revokeByDeviceId(String deviceId) {
        String deviceKey = DEVICE_SESSIONS_KEY_PREFIX + deviceId;
        Set<String> sessionIds = redisTemplate.opsForSet().members(deviceKey);
        Set<Long> userIds = new HashSet<>();
        if (sessionIds != null) {
            for (String sessionId : sessionIds) {
                Map<Object, Object> session = redisTemplate.opsForHash()
                        .entries(SESSION_KEY_PREFIX + sessionId);
                Long userId = parseLong(session.get(FIELD_USER_ID));
                if (userId != null) {
                    userIds.add(userId);
                }
                redisTemplate.delete(SESSION_KEY_PREFIX + sessionId);
            }
        }
        redisTemplate.delete(deviceKey);
        userIds.forEach(this::notifyRevoked);
    }

    private String createAccessToken(Long userId, String clientType, String deviceId,
                                     String sessionId, long version, long now) {
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(CLAIM_CLIENT_TYPE, clientType)
                .claim(CLAIM_DEVICE_ID, deviceId)
                .claim(CLAIM_SESSION_ID, sessionId)
                .claim(CLAIM_VERSION, version)
                .issuedAt(new Date(now))
                .expiration(new Date(now + properties.getAccessTtl().toMillis()))
                .signWith(signKey)
                .compact();
    }

    private void removeSession(String sessionId) {
        String sessionKey = SESSION_KEY_PREFIX + sessionId;
        Object deviceId = redisTemplate.opsForHash().get(sessionKey, FIELD_DEVICE_ID);
        redisTemplate.delete(sessionKey);
        if (deviceId != null) {
            redisTemplate.opsForSet().remove(DEVICE_SESSIONS_KEY_PREFIX + deviceId, sessionId);
        }
    }

    private void notifyRevoked(Long userId) {
        for (TokenRevokedListener listener : revokedListeners) {
            try {
                listener.onTokenRevoked(userId);
            } catch (RuntimeException e) {
                log.warn("令牌撤销通知失败: userId={}", userId, e);
            }
        }
    }

    private long currentVersion(Long userId) {
        String value = redisTemplate.opsForValue().get(TOKEN_VERSION_KEY_PREFIX + userId);
        return value == null ? 0L : parseLongOrZero(value);
    }

    private String buildSessionId(Long userId, String clientType, String deviceId) {
        String seed = userId + SID_SEED_SEPARATOR + clientType + SID_SEED_SEPARATOR + deviceId;
        return sha256Hex(seed).substring(0, SID_HEX_LENGTH);
    }

    private String randomToken() {
        byte[] bytes = new byte[RANDOM_TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String sha256Hex(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private static String stringValue(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static Long parseLong(Object value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(String.valueOf(value));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static long parseLongOrZero(Object value) {
        Long parsed = parseLong(value);
        return parsed == null ? 0L : parsed;
    }
}
