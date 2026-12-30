package com.im.platform.server.group.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 群成员导出项。
 */
@Data
@Schema(description = "群成员导出项")
public class GroupMemberExportVO {

    @Schema(description = "群成员记录 ID（游标）", type = "string")
    private Long id;

    @Schema(description = "群 ID", type = "string")
    private Long groupId;

    @Schema(description = "成员业务用户标识")
    private String externalUserId;

    @Schema(description = "角色：0-普通成员，1-群主")
    private Integer role;
}
