package com.im.platform.server.ws.dto;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.Data;

import java.util.List;

/**
 * 写入 Redis Stream 的投递事件。
 */
@Data
public class DispatchEvent {

    /**
     * 事件类型，取值见 WsProtocol 的 TYPE_* 常量。
     */
    private String type;

    /**
     * 会话 ID，消息与订阅变化事件必填。
     */
    private Long conversationId;

    /**
     * 变化动作：created / removed / updated / joined / left / dissolved / transferred。
     */
    private String action;

    /**
     * 受影响的用户列表，用于订阅表更新或批量推送。
     */
    private List<Long> userIds;

    /**
     * 定向事件的目标用户。
     */
    private Long userId;

    /**
     * 群 ID，群事件必填。
     */
    private Long groupId;

    /**
     * 下发给客户端的 data 节点。
     */
    private JsonNode data;
}
