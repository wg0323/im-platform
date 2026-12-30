package com.im.platform.client;

import com.im.platform.client.ImModels.GroupItem;
import com.im.platform.client.ImModels.ImToken;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Internal API 客户端测试。
 */
class ImClientTest {

    private HttpServer server;
    private final AtomicReference<String> capturedPath = new AtomicReference<>();
    private final AtomicReference<String> capturedToken = new AtomicReference<>();
    private final AtomicReference<String> capturedKey = new AtomicReference<>();
    private final AtomicReference<String> responseBody = new AtomicReference<>();
    private final AtomicReference<Integer> responseStatus = new AtomicReference<>(200);

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            capturedPath.set(exchange.getRequestURI().getPath());
            capturedToken.set(exchange.getRequestHeaders().getFirst("X-Internal-Token"));
            capturedKey.set(exchange.getRequestHeaders().getFirst("Idempotency-Key"));
            byte[] bytes = responseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(responseStatus.get(), bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    private ImClient client(int port) {
        ImClientProperties properties = new ImClientProperties();
        properties.setInternalEndpoints(List.of("http://127.0.0.1:" + port));
        properties.setInternalToken("internal-token");
        return new ImClient(properties);
    }

    @Test
    void should_sendIdempotencyHeaders_when_upsertUser() {
        responseBody.set("{\"code\":0,\"message\":\"ok\",\"data\":{\"imUserId\":\"123\"}}");
        Long imUserId = client(server.getAddress().getPort())
                .upsertUser("biz-1", "Alice", null);
        assertEquals(123L, imUserId);
        assertEquals("/internal/users:upsert", capturedPath.get());
        assertEquals("internal-token", capturedToken.get());
        assertNotNull(capturedKey.get());
        assertTrue(capturedKey.get().length() >= 8);
    }

    @Test
    void should_parseToken_when_issueToken() {
        responseBody.set("{\"code\":0,\"message\":\"ok\",\"data\":{\"imUserId\":\"9\","
                + "\"accessToken\":\"a\",\"accessTokenExpiresIn\":\"1800\","
                + "\"refreshToken\":\"r\",\"refreshTokenExpiresIn\":\"604800\"}}");
        ImToken token = client(server.getAddress().getPort()).issueToken("biz-1", "android", "d1");
        assertEquals(9L, token.imUserId());
        assertEquals("a", token.accessToken());
        assertEquals(1800L, token.accessTokenExpiresIn());
    }

    @Test
    void should_throwClientException_when_responseCodeNotZero() {
        responseStatus.set(403);
        responseBody.set("{\"code\":40300,\"message\":\"用户已被禁用\",\"data\":null}");
        ImClientException exception = assertThrows(ImClientException.class,
                () -> client(server.getAddress().getPort()).issueToken("biz-1", "android", "d1"));
        assertEquals(40300, exception.getCode());
        assertEquals("用户已被禁用", exception.getMessage());
    }

    @Test
    void should_failoverToNextEndpoint_when_firstUnreachable() {
        responseBody.set("{\"code\":0,\"message\":\"ok\",\"data\":{\"items\":[{\"id\":\"1\","
                + "\"name\":\"g\",\"memberCount\":2,\"isDeleted\":0}],\"nextCursor\":null}}");
        ImClientProperties properties = new ImClientProperties();
        properties.setInternalEndpoints(List.of("http://127.0.0.1:1",
                "http://127.0.0.1:" + server.getAddress().getPort()));
        properties.setInternalToken("t");
        ImClient client = new ImClient(properties);
        assertTrue(client.exportGroups(null, 10).getItems().size() == 1);
        GroupItem item = client.exportGroups(null, 10).getItems().get(0);
        assertEquals("g", item.name());
    }
}
