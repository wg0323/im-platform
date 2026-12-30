package com.im.platform.framework.ratelimit;

import com.im.platform.common.exception.BizException;
import com.im.platform.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * 基于 Redis 固定窗口的频率限制实现；Redis 不可用时放行避免限流成为单点。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RateLimitServiceImpl implements RateLimitService {

    private static final String KEY_PREFIX = "im:rl:";
    private static final long WINDOW_SECONDS = 60L;
    private static final long KEY_TTL_SECONDS = 120L;
    private static final long MILLIS_PER_MINUTE = 60_000L;
    private static final String RETRY_AFTER_HEADER = "Retry-After";
    private static final String ANONYMOUS = "anonymous";

    private final StringRedisTemplate redisTemplate;
    private final RateLimitProperties properties;

    @Override
    public void check(String scope, String userId) {
        if (!properties.isEnabled()) {
            return;
        }
        String subject = userId == null || userId.isEmpty() ? ANONYMOUS : userId;
        long minute = System.currentTimeMillis() / MILLIS_PER_MINUTE;
        String key = KEY_PREFIX + scope + ":" + subject + ":" + minute;
        Long count;
        try {
            count = redisTemplate.opsForValue().increment(key);
            if (count != null && count == 1L) {
                redisTemplate.expire(key, KEY_TTL_SECONDS, TimeUnit.SECONDS);
            }
        } catch (DataAccessException e) {
            log.warn("限流依赖 Redis 不可用，已放行: scope={}, userId={}", scope, subject, e);
            return;
        }
        int limit = properties.limitOf(scope);
        if (count != null && count > limit) {
            writeRetryAfter();
            throw new BizException(ErrorCode.RATE_LIMITED, "请求过于频繁，请稍后再试");
        }
    }

    private void writeRetryAfter() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes instanceof ServletRequestAttributes servletAttributes) {
            servletAttributes.getResponse().setHeader(RETRY_AFTER_HEADER,
                    String.valueOf(Duration.ofSeconds(WINDOW_SECONDS).toSeconds()));
        }
    }
}
