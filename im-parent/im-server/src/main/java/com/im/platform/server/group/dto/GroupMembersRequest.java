package com.im.platform.server.group.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import lombok.Data;

import java.util.List;

/**
 * 群成员批量操作请求。
 */
@Data
@Schema(description = "群成员批量操作请求")
public class GroupMembersRequest {

    @Schema(description = "用户 ID 列表", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "用户列表不能为空")
    private List<Long> userIds;
}
