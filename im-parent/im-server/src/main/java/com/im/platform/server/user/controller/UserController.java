package com.im.platform.server.user.controller;

import com.im.platform.common.response.Result;
import com.im.platform.framework.security.AuthPrincipal;
import com.im.platform.server.user.service.UserService;
import com.im.platform.server.user.vo.UserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户资料接口。
 */
@Tag(name = "用户")
@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @Operation(summary = "查看我的资料")
    @ApiResponse(responseCode = "200", description = "当前用户的 IM 绑定资料")
    @GetMapping("/me")
    public Result<UserVO> me(@AuthenticationPrincipal AuthPrincipal authUser) {
        return Result.ok(userService.getMe(authUser.userId()));
    }

    @Operation(summary = "搜索用户")
    @ApiResponse(responseCode = "200", description = "昵称前缀或完整 externalUserId 精确匹配的用户列表，最多 20 条")
    @GetMapping("/search")
    public Result<List<UserVO>> search(
            @Parameter(description = "昵称前缀或完整 externalUserId", required = true)
            @RequestParam String keyword,
            @AuthenticationPrincipal AuthPrincipal authUser) {
        return Result.ok(userService.search(authUser.userId(), keyword));
    }
}
