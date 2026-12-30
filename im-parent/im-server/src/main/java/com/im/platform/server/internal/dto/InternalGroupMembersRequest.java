package com.im.platform.server.internal.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * 业务侧群成员批量请求。
 */
@Data
@Schema(description = "业务侧群成员批量请求")
public class InternalGroupMembersRequest {

    @Schema(description = "成员业务标识列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "成员列表不能为空")
    private List<String> externalUserIds;
}
