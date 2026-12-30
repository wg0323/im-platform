package com.im.platform.server.auth.controller;

import com.im.platform.common.response.Result;
import com.im.platform.framework.security.AuthPrincipal;
import com.im.platform.framework.token.TokenPair;
import com.im.platform.framework.token.TokenService;
import com.im.platform.server.auth.dto.RefreshRequest;
import com.im.platform.server.auth.vo.TokenVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 客户端令牌接口：刷新与登出。
 */
@Tag(name = "认证")
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final TokenService tokenService;

    @Operation(summary = "刷新令牌")
    @ApiResponse(responseCode = "200", description = "返回新令牌对；旧刷新令牌 30 秒宽限期")
    @PostMapping("/refresh")
    public Result<TokenVO> refresh(@RequestBody @Valid RefreshRequest request) {
        TokenPair pair = tokenService.refresh(request.getRefreshToken());
        return Result.ok(new TokenVO(pair.accessToken(), pair.accessExpiresIn(),
                pair.refreshToken(), pair.refreshExpiresIn()));
    }

    @Operation(summary = "登出当前设备")
    @ApiResponse(responseCode = "200", description = "撤销当前设备会话")
    @PostMapping("/logout")
    public Result<Void> logout(@AuthenticationPrincipal AuthPrincipal authUser) {
        tokenService.logout(authUser);
        return Result.ok();
    }
}
