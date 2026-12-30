package com.im.platform.server.config;

import com.im.platform.framework.config.InternalProperties;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 端口作用域过滤：公网端口只服务 /api，Internal 端口只服务 /internal。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
@RequiredArgsConstructor
public class PortScopeFilter extends OncePerRequestFilter {

    private static final String API_PATH = "/api";
    private static final String INTERNAL_PATH = "/internal";

    private final InternalProperties properties;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();
        boolean internalPort = request.getLocalPort() == properties.getPort();
        if (matches(path, INTERNAL_PATH) && !internalPort) {
            response.sendError(HttpStatus.NOT_FOUND.value());
            return;
        }
        if (matches(path, API_PATH) && internalPort) {
            response.sendError(HttpStatus.NOT_FOUND.value());
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static boolean matches(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }
}
