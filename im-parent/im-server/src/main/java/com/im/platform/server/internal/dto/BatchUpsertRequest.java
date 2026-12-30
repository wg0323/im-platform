package com.im.platform.server.internal.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 批量用户同步请求。
 */
@Data
@Schema(description = "批量用户同步请求")
public class BatchUpsertRequest {

    @Schema(description = "用户列表，单次最多 500 条", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotEmpty(message = "用户列表不能为空")
    @Size(max = 500, message = "单次最多同步 500 条")
    @Valid
    private List<UserUpsertRequest> users;
}
