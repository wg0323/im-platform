package com.im.platform.server.ws.stream;

import com.im.platform.server.ws.config.WsProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.stream.StreamInfo;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/**
 * 死消费组清理：每实例独立消费组是广播语义，实例下线后其组不会被其他实例接管，
 * 由本任务在实例租约过期后销毁该组及其 PEL，客户端重连后按会话 afterSeq 补拉。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DeadGroupCleaner {

    private static final String GROUP_PREFIX = "gw-";

    private final RedisConnectionFactory connectionFactory;
    private final InstanceLease instanceLease;
    private final WsProperties properties;
    private final DeadGroupMetrics deadGroupMetrics;

    /**
     * 扫描并清理下线实例的消费组。
     */
    @Scheduled(fixedDelayString = "${im.ws.dead-group-check-interval-ms:60000}")
    public void cleanDeadGroups() {
        String streamKey = properties.getStreamKey();
        byte[] keyBytes = streamKey.getBytes(StandardCharsets.UTF_8);
        String currentGroup = GROUP_PREFIX + properties.getInstanceId();
        try (RedisConnection connection = connectionFactory.getConnection()) {
            StreamInfo.XInfoGroups groups = connection.streamCommands().xInfoGroups(keyBytes);
            for (StreamInfo.XInfoGroup group : groups) {
                String groupName = group.groupName();
                if (!shouldClean(groupName, currentGroup)) {
                    continue;
                }
                String instanceId = groupName.substring(GROUP_PREFIX.length());
                if (instanceLease.isActive(instanceId)) {
                    continue;
                }
                connection.streamCommands().xGroupDestroy(keyBytes, groupName);
                deadGroupMetrics.recordDestroyed();
                log.warn("已清理失效实例消费组: stream={}, group={}", streamKey, groupName);
            }
        } catch (RuntimeException e) {
            log.warn("扫描消费组失败: stream={}", streamKey, e);
        }
    }

    /**
     * 判断消费组是否属于需要清理的目标（本实例组与保留前缀之外的组不处理）。
     *
     * @param groupName    消费组名
     * @param currentGroup 本实例消费组名
     * @return true 表示候选清理组
     */
    static boolean shouldClean(String groupName, String currentGroup) {
        return groupName != null && groupName.startsWith(GROUP_PREFIX) && !groupName.equals(currentGroup);
    }
}
