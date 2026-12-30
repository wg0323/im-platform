package com.im.platform.server.user.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户信息。
 */
@Data
@Schema(description = "用户信息")
public class UserVO {

    @Schema(description = "用户 ID", type = "string", example = "1840000000000000001")
    private Long id;

    @Schema(description = "业务系统用户标识", example = "biz-1001")
    private String externalUserId;

    @Schema(description = "昵称", example = "Alice")
    private String nickname;

    @Schema(description = "头像 URL", example = "https://cdn.example.com/avatar/a.png")
    private String avatarUrl;

    @Schema(description = "个性签名", example = "Hello IM")
    private String signature;

    @Schema(description = "状态：0-正常，1-禁用", example = "0")
    private Integer status;

    @Schema(description = "创建时间", example = "2026-12-10 12:00:00")
    private LocalDateTime createTime;
}
