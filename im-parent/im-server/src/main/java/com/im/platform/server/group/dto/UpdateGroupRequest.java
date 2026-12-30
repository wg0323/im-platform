package com.im.platform.server.group.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 修改群资料请求。
 */
@Data
@Schema(description = "修改群资料请求")
public class UpdateGroupRequest {

    @Schema(description = "群名称，1~64 个字符；不传表示不修改", example = "产品讨论组")
    @Size(max = 64, message = "群名称不能超过 64 个字符")
    private String name;

    @Schema(description = "群头像图片媒体 ID（需为群主已上传的图片）；不传表示不修改", type = "string")
    private Long avatarFileId;
}
