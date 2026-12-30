package com.im.platform.client;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.im.platform.client.ImModels.FriendEdgeItem;
import com.im.platform.client.ImModels.GroupId;
import com.im.platform.client.ImModels.GroupItem;
import com.im.platform.client.ImModels.GroupMemberItem;
import com.im.platform.client.ImModels.ImToken;
import com.im.platform.client.ImModels.ImUserId;
import com.im.platform.client.ImModels.UserUpsert;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * IM Internal API 客户端：按地址列表顺序故障转移。
 */
public class ImClient {

    private static final String TOKEN_HEADER = "X-Internal-Token";
    private static final String IDEMPOTENCY_HEADER = "Idempotency-Key";
    private static final String DIGEST_HEADER = "Content-Digest";
    private static final String CONTENT_TYPE = "application/json; charset=utf-8";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final int HTTP_OK = 200;

    private final ImClientProperties properties;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public ImClient(ImClientProperties properties) {
        this.properties = properties;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(properties.getTimeout() == null
                        ? Duration.ofSeconds(5) : properties.getTimeout())
                .build();
        this.objectMapper = new ObjectMapper()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
                .setSerializationInclusion(JsonInclude.Include.NON_NULL);
    }

    public Long upsertUser(String externalUserId, String nickname, String avatarUrl) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("externalUserId", externalUserId);
        body.put("nickname", nickname);
        body.put("avatarUrl", avatarUrl);
        JsonNode data = call("POST", "/internal/users:upsert", body, true);
        return data.get("imUserId").asLong();
    }

    public List<Long> batchUpsertUsers(List<UserUpsert> users) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("users", users);
        JsonNode data = call("POST", "/internal/users:batchUpsert", body, true);
        return readValue(data, new TypeReference<List<ImUserId>>() {
        }).stream().map(ImUserId::imUserId).toList();
    }

    public void updateUserStatus(String externalUserId, int status) {
        call("POST", "/internal/users/" + encode(externalUserId) + "/status",
                Map.of("status", status), true);
    }

    public void deleteUser(String externalUserId, boolean purge, String transferOwnerTo) {
        String path = "/internal/users/" + encode(externalUserId)
                + "?purge=" + purge
                + (transferOwnerTo == null ? "" : "&transferOwnerTo=" + encode(transferOwnerTo));
        call("DELETE", path, null, false);
    }

    public ImToken issueToken(String externalUserId, String clientType, String deviceId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("externalUserId", externalUserId);
        body.put("clientType", clientType);
        body.put("deviceId", deviceId);
        JsonNode data = call("POST", "/internal/auth/token", body, false);
        return convertValue(data, ImToken.class);
    }

    public void revoke(String externalUserId, String deviceId) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("externalUserId", externalUserId);
        body.put("deviceId", deviceId);
        call("POST", "/internal/auth/revoke", body, false);
    }

    public List<String> listFriends(String externalUserId) {
        JsonNode data = call("GET", "/internal/friends/" + encode(externalUserId), null, false);
        return readValue(data, new TypeReference<List<String>>() {
        });
    }

    public void putFriend(String from, String to) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("from", from);
        body.put("to", to);
        call("PUT", "/internal/friends", body, true);
    }

    public void deleteFriend(String from, String to) {
        call("DELETE", "/internal/friends?from=" + encode(from) + "&to=" + encode(to), null, false);
    }

    public Long createGroup(String ownerExternalUserId, String name, List<String> memberExternalUserIds) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("ownerExternalUserId", ownerExternalUserId);
        body.put("name", name);
        body.put("memberExternalUserIds", memberExternalUserIds);
        JsonNode data = call("POST", "/internal/groups", body, true);
        return convertValue(data, GroupId.class).groupId();
    }

    public void addGroupMembers(Long groupId, List<String> externalUserIds) {
        call("POST", "/internal/groups/" + groupId + "/members:add",
                Map.of("externalUserIds", externalUserIds), true);
    }

    public void removeGroupMembers(Long groupId, List<String> externalUserIds) {
        call("POST", "/internal/groups/" + groupId + "/members:remove",
                Map.of("externalUserIds", externalUserIds), true);
    }

    public void dissolveGroup(Long groupId) {
        call("DELETE", "/internal/groups/" + groupId, null, false);
    }

    public ImPage<GroupItem> exportGroups(Long cursor, int limit) {
        JsonNode data = call("GET", pageQuery("/internal/groups", cursor, limit), null, false);
        return convertPage(data, new TypeReference<ImPage<GroupItem>>() {
        });
    }

    public ImPage<GroupMemberItem> exportGroupMembers(Long groupId, Long cursor, int limit) {
        JsonNode data = call("GET", pageQuery("/internal/groups/" + groupId + "/members", cursor, limit),
                null, false);
        return convertPage(data, new TypeReference<ImPage<GroupMemberItem>>() {
        });
    }

    public ImPage<FriendEdgeItem> exportFriends(Long cursor, int limit) {
        JsonNode data = call("GET", pageQuery("/internal/friends/export", cursor, limit), null, false);
        return convertPage(data, new TypeReference<ImPage<FriendEdgeItem>>() {
        });
    }

    private JsonNode call(String method, String path, Object body, boolean idempotent) {
        byte[] bodyBytes = serialize(body);
        ImClientException last = null;
        for (String baseUrl : properties.getInternalEndpoints()) {
            try {
                JsonNode data = callOnce(baseUrl, method, path, bodyBytes, idempotent);
                if (data != null) {
                    return data;
                }
            } catch (IOException e) {
                last = new ImClientException("调用 IM 失败: " + baseUrl + path, e);
            }
        }
        if (last != null) {
            throw last;
        }
        throw new ImClientException(-1, "调用 IM 失败: " + path);
    }

    private JsonNode callOnce(String baseUrl, String method, String path, byte[] bodyBytes, boolean idempotent)
            throws IOException {
        String normalizedBase = baseUrl.endsWith("/")
                ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(normalizedBase + path))
                .timeout(properties.getTimeout() == null ? Duration.ofSeconds(5) : properties.getTimeout())
                .header("Content-Type", CONTENT_TYPE)
                .header(TOKEN_HEADER, properties.getInternalToken());
        if (idempotent) {
            String key = UUID.randomUUID().toString().replace("-", "");
            builder.header(IDEMPOTENCY_HEADER, key)
                    .header(DIGEST_HEADER, contentDigest(bodyBytes));
        }
        HttpRequest.BodyPublisher publisher = bodyBytes == null
                ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofByteArray(bodyBytes);
        builder.method(method, publisher);
        HttpResponse<String> response;
        try {
            response = httpClient.send(builder.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ImClientException(-1, "调用 IM 被中断: " + path, e);
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(response.body());
        } catch (JsonProcessingException e) {
            if (response.statusCode() != HTTP_OK) {
                throw new ImClientException(-1, "IM 返回非 JSON 响应: status=" + response.statusCode());
            }
            throw new ImClientException(-1, "IM 响应解析失败: " + path, e);
        }
        if (root == null || !root.has("code")) {
            throw new ImClientException(-1, "IM 响应格式异常: " + path);
        }
        int code = root.path("code").asInt();
        if (code != 0) {
            throw new ImClientException(code, root.path("message").asText(""));
        }
        return root.get("data");
    }

    private byte[] serialize(Object body) {
        if (body == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsBytes(body);
        } catch (JsonProcessingException e) {
            throw new ImClientException(-1, "请求序列化失败", e);
        }
    }

    private <T> T readValue(JsonNode data, TypeReference<T> type) {
        return objectMapper.convertValue(data, type);
    }

    private <T> T convertValue(JsonNode data, Class<T> type) {
        return objectMapper.convertValue(data, type);
    }

    private <T> T convertPage(JsonNode data, TypeReference<T> type) {
        return objectMapper.convertValue(data, type);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String pageQuery(String path, Long cursor, int limit) {
        return path + "?limit=" + limit + (cursor == null ? "" : "&cursor=" + cursor);
    }

    private static String contentDigest(byte[] bodyBytes) {
        byte[] payload = bodyBytes == null ? new byte[0] : bodyBytes;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return "sha-256=:" + Base64.getEncoder().encodeToString(digest.digest(payload)) + ":";
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
