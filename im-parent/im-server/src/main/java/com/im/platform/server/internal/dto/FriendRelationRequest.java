package com.im.platform.server.internal.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 业务侧好友关系请求。
 */
@Data
@Schema(description = "业务侧好友关系请求")
public class FriendRelationRequest {

    @Schema(description = "用户 A 的业务标识", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "from 不能为空")
    @Size(max = 64, message = "from 长度不能超过 64")
    private String from;

    @Schema(description = "用户 B 的业务标识", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "to 不能为空")
    @Size(max = 64, message = "to 长度不能超过 64")
    private String to;
}
