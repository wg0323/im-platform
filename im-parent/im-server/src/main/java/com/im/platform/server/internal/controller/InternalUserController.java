package com.im.platform.server.internal.controller;

import com.im.platform.common.response.Result;
import com.im.platform.framework.idempotency.Idempotent;
import com.im.platform.server.internal.dto.BatchUpsertRequest;
import com.im.platform.server.internal.dto.UserStatusRequest;
import com.im.platform.server.internal.dto.UserUpsertRequest;
import com.im.platform.server.internal.service.InternalUserService;
import com.im.platform.server.internal.vo.InternalUserVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 业务侧用户同步与回收接口。
 */
@Tag(name = "Internal 用户")
@RestController
@RequestMapping("/internal")
@RequiredArgsConstructor
public class InternalUserController {

    private static final String KEY_NOTE = "幂等键，8~128 位 [A-Za-z0-9_-]";
    private static final String DIGEST_NOTE = "请求体摘要，sha-256=:<base64>:";

    private final InternalUserService internalUserService;

    @Operation(summary = "同步单个用户")
    @ApiResponse(responseCode = "200", description = "返回 IM 用户 ID；同 key 重放返回首次结果")
    @Idempotent(scope = "internal.user.upsert")
    @PostMapping("/users:upsert")
    public Result<InternalUserVO> upsert(
            @Parameter(description = KEY_NOTE, required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Parameter(description = DIGEST_NOTE, required = true)
            @RequestHeader(value = "Content-Digest", required = false) String contentDigest,
            @RequestBody @Valid UserUpsertRequest request) {
        return Result.ok(internalUserService.upsert(request));
    }

    @Operation(summary = "批量同步用户")
    @ApiResponse(responseCode = "200", description = "按输入顺序返回 IM 用户 ID 列表；单次最多 500 条")
    @Idempotent(scope = "internal.user.batch")
    @PostMapping("/users:batchUpsert")
    public Result<List<InternalUserVO>> batchUpsert(
            @Parameter(description = KEY_NOTE, required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Parameter(description = DIGEST_NOTE, required = true)
            @RequestHeader(value = "Content-Digest", required = false) String contentDigest,
            @RequestBody @Valid BatchUpsertRequest request) {
        return Result.ok(internalUserService.batchUpsert(request.getUsers()));
    }

    @Operation(summary = "启用或禁用用户")
    @ApiResponse(responseCode = "200", description = "禁用时撤销该用户全部令牌并断开在线连接")
    @Idempotent(scope = "internal.user.status")
    @PostMapping("/users/{externalUserId}/status")
    public Result<Void> updateStatus(
            @Parameter(description = KEY_NOTE, required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Parameter(description = DIGEST_NOTE, required = true)
            @RequestHeader(value = "Content-Digest", required = false) String contentDigest,
            @Parameter(description = "业务用户标识", required = true)
            @PathVariable String externalUserId,
            @RequestBody @Valid UserStatusRequest request) {
        internalUserService.updateStatus(externalUserId, request.getStatus());
        return Result.ok();
    }

    @Operation(summary = "删除用户")
    @ApiResponse(responseCode = "200", description = "清理关系、撤销令牌并断开在线连接；默认保留历史消息")
    @DeleteMapping("/users/{externalUserId}")
    public Result<Void> delete(
            @Parameter(description = "业务用户标识", required = true)
            @PathVariable String externalUserId,
            @Parameter(description = "是否同时清理其消息与会话成员")
            @RequestParam(defaultValue = "false") boolean purge,
            @Parameter(description = "群主优先转交的业务用户标识；不传则解散其群")
            @RequestParam(required = false) String transferOwnerTo) {
        internalUserService.deleteUser(externalUserId, purge, transferOwnerTo);
        return Result.ok();
    }
}
