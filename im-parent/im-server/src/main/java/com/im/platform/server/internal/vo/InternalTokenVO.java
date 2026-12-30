package com.im.platform.server.internal.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 换票结果。
 */
@Data
@AllArgsConstructor
@Schema(description = "换票结果")
public class InternalTokenVO {

    @Schema(description = "IM 用户 ID", type = "string")
    private Long imUserId;

    @Schema(description = "访问令牌")
    private String accessToken;

    @Schema(description = "访问令牌有效秒数")
    private Long accessTokenExpiresIn;

    @Schema(description = "刷新令牌")
    private String refreshToken;

    @Schema(description = "刷新令牌有效秒数")
    private Long refreshTokenExpiresIn;
}
