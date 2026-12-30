package com.im.platform.server.webhook.service.impl;

import com.im.platform.server.webhook.WebhookSigner;
import com.im.platform.server.webhook.config.WebhookProperties;
import com.im.platform.server.webhook.service.WebhookSender;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * 基于 JDK HttpClient 的 Webhook 投递实现。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JdkWebhookSender implements WebhookSender {

    private static final int CONNECT_TIMEOUT_SECONDS = 5;
    private static final int HTTP_OK_MIN = 200;
    private static final int HTTP_OK_MAX = 299;
    private static final String HEADER_EVENT_ID = "X-IM-Event-Id";
    private static final String HEADER_TIMESTAMP = "X-IM-Timestamp";
    private static final String HEADER_SIGNATURE = "X-IM-Signature";
    private static final String HEADER_CONTENT_TYPE = "Content-Type";

    private final WebhookProperties properties;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(CONNECT_TIMEOUT_SECONDS))
            .build();

    @Override
    public boolean send(String eventId, String body) {
        String timestamp = String.valueOf(System.currentTimeMillis());
        String signature = WebhookSigner.sign(properties.getSecret(), timestamp, body);
        HttpRequest request = HttpRequest.newBuilder(URI.create(properties.getUrl()))
                .timeout(properties.getTimeout())
                .header(HEADER_CONTENT_TYPE, "application/json; charset=UTF-8")
                .header(HEADER_EVENT_ID, eventId)
                .header(HEADER_TIMESTAMP, timestamp)
                .header(HEADER_SIGNATURE, signature)
                .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                .build();
        try {
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            boolean success = response.statusCode() >= HTTP_OK_MIN && response.statusCode() <= HTTP_OK_MAX;
            if (!success) {
                log.warn("Webhook 投递失败: eventId={}, status={}", eventId, response.statusCode());
            }
            return success;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("Webhook 投递被中断: eventId={}", eventId, e);
            return false;
        } catch (Exception e) {
            log.warn("Webhook 投递异常: eventId={}", eventId, e);
            return false;
        }
    }
}
