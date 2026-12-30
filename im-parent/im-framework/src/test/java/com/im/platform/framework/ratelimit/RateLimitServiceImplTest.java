package com.im.platform.framework.ratelimit;

import com.im.platform.common.exception.BizException;
import com.im.platform.common.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * 频率限制实现测试。
 */
@ExtendWith(MockitoExtension.class)
class RateLimitServiceImplTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    private RateLimitServiceImpl service;

    @BeforeEach
    void setUp() {
        RateLimitProperties properties = new RateLimitProperties();
        properties.setEnabled(true);
        properties.setMessagePerMinute(2);
        service = new RateLimitServiceImpl(redisTemplate, properties);
    }

    @Test
    void should_pass_when_countWithinLimit() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment(anyString())).thenReturn(1L).thenReturn(2L);
        assertDoesNotThrow(() -> service.check(RateLimitScope.MESSAGE_SEND, "1"));
        assertDoesNotThrow(() -> service.check(RateLimitScope.MESSAGE_SEND, "1"));
    }

    @Test
    void should_throwRateLimited_when_countExceedsLimit() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment(anyString())).thenReturn(3L);
        BizException exception = assertThrows(BizException.class,
                () -> service.check(RateLimitScope.MESSAGE_SEND, "1"));
        assertEquals(ErrorCode.RATE_LIMITED, exception.getErrorCode());
    }

    @Test
    void should_pass_when_redisUnavailable() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.increment(anyString()))
                .thenThrow(new RedisConnectionFailureException("down"));
        assertDoesNotThrow(() -> service.check(RateLimitScope.MESSAGE_SEND, "1"));
    }
}
