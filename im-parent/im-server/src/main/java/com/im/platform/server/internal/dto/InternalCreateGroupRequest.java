package com.im.platform.server.internal.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 业务侧建群请求。
 */
@Data
@Schema(description = "业务侧建群请求")
public class InternalCreateGroupRequest {

    @Schema(description = "群主业务标识", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotBlank(message = "ownerExternalUserId 不能为空")
    @Size(max = 64, message = "ownerExternalUserId 长度不能超过 64")
    private String ownerExternalUserId;

    @Schema(description = "群名称", requiredMode = Schema.RequiredMode.REQUIRED, example = "项目群")
    @NotBlank(message = "群名称不能为空")
    @Size(max = 64, message = "群名称不能超过 64 个字符")
    private String name;

    @Schema(description = "初始成员业务标识列表（不含群主）")
    private List<String> memberExternalUserIds;
}
