package com.im.platform.server.group.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 转让群主请求。
 */
@Data
@Schema(description = "转让群主请求")
public class TransferOwnerRequest {

    @Schema(description = "新群主用户 ID，必须是群成员", type = "string", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "新群主不能为空")
    private Long newOwnerUserId;
}
