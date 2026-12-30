package com.im.platform.server.friend.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

/**
 * 好友关系导出项。
 */
@Data
@Schema(description = "好友关系导出项")
public class FriendExportVO {

    @Schema(description = "好友关系记录 ID（游标）", type = "string")
    private Long id;

    @Schema(description = "发起方业务用户标识")
    private String fromExternalUserId;

    @Schema(description = "接收方业务用户标识")
    private String toExternalUserId;
}
