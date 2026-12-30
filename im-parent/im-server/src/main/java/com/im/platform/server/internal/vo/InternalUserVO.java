package com.im.platform.server.internal.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 内部用户映射结果。
 */
@Data
@AllArgsConstructor
@Schema(description = "内部用户映射结果")
public class InternalUserVO {

    @Schema(description = "IM 用户 ID", type = "string")
    private Long imUserId;
}
