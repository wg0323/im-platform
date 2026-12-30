package com.im.platform.server.internal.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 内部用户同步请求。
 */
@Data
@Schema(description = "内部用户同步请求")
public class UserUpsertRequest {

    @Schema(description = "业务系统用户标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "biz-1001")
    @NotBlank(message = "externalUserId 不能为空")
    @Size(max = 64, message = "externalUserId 长度不能超过 64")
    private String externalUserId;

    @Schema(description = "昵称", example = "Alice")
    @Size(max = 32, message = "昵称长度不能超过 32")
    private String nickname;

    @Schema(description = "头像 URL", example = "https://cdn.example.com/avatar/a.png")
    @Size(max = 512, message = "头像 URL 长度不能超过 512")
    private String avatarUrl;
}
