package com.im.platform.server.internal.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 换取 IM 令牌请求。
 */
@Data
@Schema(description = "换取 IM 令牌请求")
public class AuthTokenRequest {

    @Schema(description = "业务系统用户标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "biz-1001")
    @NotBlank(message = "externalUserId 不能为空")
    @Size(max = 64, message = "externalUserId 长度不能超过 64")
    private String externalUserId;

    @Schema(description = "客户端类型", requiredMode = Schema.RequiredMode.REQUIRED, example = "android")
    @NotBlank(message = "clientType 不能为空")
    @Size(max = 32, message = "clientType 长度不能超过 32")
    private String clientType;

    @Schema(description = "设备标识", requiredMode = Schema.RequiredMode.REQUIRED, example = "device-01")
    @NotBlank(message = "deviceId 不能为空")
    @Size(max = 64, message = "deviceId 长度不能超过 64")
    private String deviceId;
}
