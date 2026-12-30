package com.im.platform.server.internal.controller;

import com.im.platform.common.response.Result;
import com.im.platform.server.internal.dto.AuthTokenRequest;
import com.im.platform.server.internal.dto.RevokeRequest;
import com.im.platform.server.internal.service.InternalAuthService;
import com.im.platform.server.internal.vo.InternalTokenVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 业务侧换票与撤销接口。
 */
@Tag(name = "Internal 认证")
@RestController
@RequestMapping("/internal/auth")
@RequiredArgsConstructor
public class InternalAuthController {

    private final InternalAuthService internalAuthService;

    @Operation(summary = "换取 IM 令牌")
    @ApiResponse(responseCode = "200", description = "返回 IM 用户 ID 与令牌对；同一设备三元组轮换现有会话")
    @PostMapping("/token")
    public Result<InternalTokenVO> token(@RequestBody @Valid AuthTokenRequest request) {
        return Result.ok(internalAuthService.issueToken(request));
    }

    @Operation(summary = "撤销 IM 令牌")
    @ApiResponse(responseCode = "200", description = "按 externalUserId 或 deviceId 撤销令牌并断开在线连接")
    @PostMapping("/revoke")
    public Result<Void> revoke(@RequestBody @Valid RevokeRequest request) {
        internalAuthService.revoke(request);
        return Result.ok();
    }
}
