package com.im.platform.server.chat.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 获取或创建单聊会话请求。
 */
@Data
@Schema(description = "获取或创建单聊会话请求")
public class SingleConversationRequest {

    @Schema(description = "对方用户 ID", type = "string", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "对方用户不能为空")
    private Long userId;
}
