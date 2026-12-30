package com.im.platform.server.config;

import com.im.platform.framework.config.InternalProperties;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 端口作用域过滤测试。
 */
class PortScopeFilterTest {

    private static final int PUBLIC_PORT = 8080;
    private static final int INTERNAL_PORT = 18080;

    private final PortScopeFilter filter = new PortScopeFilter(properties());

    private static InternalProperties properties() {
        InternalProperties properties = new InternalProperties();
        properties.setPort(INTERNAL_PORT);
        return properties;
    }

    @Test
    void should_return404_when_internalPathOnPublicPort() throws Exception {
        boolean[] invoked = {false};
        MockHttpServletResponse response = doFilter(PUBLIC_PORT, "/internal/ping", invoked);
        assertEquals(404, response.getStatus());
        assertFalse(invoked[0]);
    }

    @Test
    void should_return404_when_apiPathOnInternalPort() throws Exception {
        boolean[] invoked = {false};
        MockHttpServletResponse response = doFilter(INTERNAL_PORT, "/api/ping", invoked);
        assertEquals(404, response.getStatus());
        assertFalse(invoked[0]);
    }

    @Test
    void should_pass_when_apiPathOnPublicPort() throws Exception {
        boolean[] invoked = {false};
        MockHttpServletResponse response = doFilter(PUBLIC_PORT, "/api/ping", invoked);
        assertEquals(200, response.getStatus());
        assertTrue(invoked[0]);
    }

    @Test
    void should_pass_when_internalPathOnInternalPort() throws Exception {
        boolean[] invoked = {false};
        MockHttpServletResponse response = doFilter(INTERNAL_PORT, "/internal/ping", invoked);
        assertEquals(200, response.getStatus());
        assertTrue(invoked[0]);
    }

    @Test
    void should_return404_when_exactInternalPathOnPublicPort() throws Exception {
        boolean[] invoked = {false};
        MockHttpServletResponse response = doFilter(PUBLIC_PORT, "/internal", invoked);
        assertEquals(404, response.getStatus());
        assertFalse(invoked[0]);
    }

    private MockHttpServletResponse doFilter(int localPort, String path, boolean[] invoked) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setLocalPort(localPort);
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain chain = (servletRequest, servletResponse) -> invoked[0] = true;
        filter.doFilter(request, response, chain);
        return response;
    }
}
