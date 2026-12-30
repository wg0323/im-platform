package com.im.platform.server.webhook.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * Webhook 事件 outbox。
 */
@Data
@TableName("im_event_outbox")
public class OutboxEvent implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    /** 主键（雪花）。 */
    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    /** 事件 ID（唯一，用于接收方幂等与请求头）。 */
    private String eventId;

    /** 事件类型。 */
    private String eventType;

    /** 事件信封 JSON：{eventId, eventType, occurredAt, data}。 */
    private String payload;

    /** 状态：PENDING / SENDING / RETRY / SENT / FAILED。 */
    private String status;

    /** 已失败次数。 */
    private Integer retryCount;

    /** 下次重试时间。 */
    private LocalDateTime nextRetryAt;

    /** 创建时间。 */
    private LocalDateTime createTime;
}
