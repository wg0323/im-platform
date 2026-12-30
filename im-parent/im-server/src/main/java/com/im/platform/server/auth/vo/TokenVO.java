package com.im.platform.server.auth.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 令牌对。
 */
@Data
@AllArgsConstructor
@Schema(description = "令牌对")
public class TokenVO {

    @Schema(description = "访问令牌")
    private String accessToken;

    @Schema(description = "访问令牌有效秒数")
    private Long accessTokenExpiresIn;

    @Schema(description = "刷新令牌")
    private String refreshToken;

    @Schema(description = "刷新令牌有效秒数")
    private Long refreshTokenExpiresIn;
}
