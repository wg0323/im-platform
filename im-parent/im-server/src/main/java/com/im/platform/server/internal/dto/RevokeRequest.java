package com.im.platform.server.internal.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 撤销令牌请求：externalUserId、deviceId 至少传一个。
 */
@Data
@Schema(description = "撤销令牌请求")
public class RevokeRequest {

    @Schema(description = "业务系统用户标识；仅传它表示撤销该用户全部令牌")
    @Size(max = 64, message = "externalUserId 长度不能超过 64")
    private String externalUserId;

    @Schema(description = "设备标识；传它表示撤销该设备上的会话")
    @Size(max = 64, message = "deviceId 长度不能超过 64")
    private String deviceId;
}
