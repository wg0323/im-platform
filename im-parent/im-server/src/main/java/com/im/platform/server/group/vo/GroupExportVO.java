package com.im.platform.server.group.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 群导出项。
 */
@Data
@Schema(description = "群导出项")
public class GroupExportVO {

    @Schema(description = "群 ID（游标）", type = "string")
    private Long id;

    @Schema(description = "群名称")
    private String name;

    @Schema(description = "群主业务用户标识")
    private String ownerExternalUserId;

    @Schema(description = "成员数量")
    private Integer memberCount;

    @Schema(description = "逻辑删除标记：0-正常，1-已解散")
    private Integer isDeleted;
}
