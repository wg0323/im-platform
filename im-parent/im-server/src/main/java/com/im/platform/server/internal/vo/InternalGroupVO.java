package com.im.platform.server.internal.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 业务侧建群结果。
 */
@Data
@AllArgsConstructor
@Schema(description = "业务侧建群结果")
public class InternalGroupVO {

    @Schema(description = "群 ID", type = "string")
    private Long groupId;
}
