package com.im.platform.framework.ratelimit;

import com.im.platform.framework.security.CurrentUserProvider;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

/**
 * 限流切面。
 */
@Aspect
@Component
@RequiredArgsConstructor
public class RateLimitAspect {

    private final RateLimitService rateLimitService;
    private final CurrentUserProvider currentUserProvider;

    @Around("@annotation(rateLimit)")
    public Object around(ProceedingJoinPoint point, RateLimit rateLimit) throws Throwable {
        rateLimitService.check(rateLimit.value(), currentUserProvider.getUserId());
        return point.proceed();
    }
}
