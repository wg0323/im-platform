package com.im.platform.server.internal.controller;

import com.im.platform.common.response.CursorPage;
import com.im.platform.common.response.Result;
import com.im.platform.framework.idempotency.Idempotent;
import com.im.platform.server.friend.vo.FriendExportVO;
import com.im.platform.server.internal.dto.FriendRelationRequest;
import com.im.platform.server.internal.service.InternalRelationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 业务侧好友关系管理接口。
 */
@Tag(name = "Internal 好友")
@RestController
@RequestMapping("/internal/friends")
@RequiredArgsConstructor
public class InternalFriendController {

    private static final String KEY_NOTE = "幂等键，8~128 位 [A-Za-z0-9_-]";
    private static final String DIGEST_NOTE = "请求体摘要，sha-256=:<base64>:";

    private final InternalRelationService internalRelationService;

    @Operation(summary = "查询好友业务标识列表")
    @ApiResponse(responseCode = "200", description = "该用户的好友 externalUserId 列表")
    @GetMapping("/{externalUserId}")
    public Result<List<String>> list(
            @Parameter(description = "业务用户标识", required = true)
            @PathVariable String externalUserId) {
        return Result.ok(internalRelationService.listFriends(externalUserId));
    }

    @Operation(summary = "建立好友关系")
    @ApiResponse(responseCode = "200", description = "双向好友关系，幂等")
    @Idempotent(scope = "internal.friend.put")
    @PutMapping
    public Result<Void> put(
            @Parameter(description = KEY_NOTE, required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Parameter(description = DIGEST_NOTE, required = true)
            @RequestHeader(value = "Content-Digest", required = false) String contentDigest,
            @RequestBody @Valid FriendRelationRequest request) {
        internalRelationService.putFriends(request);
        return Result.ok();
    }

    @Operation(summary = "解除好友关系")
    @ApiResponse(responseCode = "200", description = "双向解除，幂等")
    @DeleteMapping
    public Result<Void> delete(
            @Parameter(description = "用户 A 业务标识", required = true) @RequestParam String from,
            @Parameter(description = "用户 B 业务标识", required = true) @RequestParam String to) {
        internalRelationService.deleteFriends(from, to);
        return Result.ok();
    }

    @Operation(summary = "游标导出好友关系")
    @ApiResponse(responseCode = "200", description = "按关系记录 ID 升序的游标分页")
    @GetMapping("/export")
    public Result<CursorPage<FriendExportVO>> export(
            @Parameter(description = "游标（上一页 nextCursor）") @RequestParam(required = false) Long cursor,
            @Parameter(description = "每页条数，默认 50，最大 200")
            @RequestParam(defaultValue = "50") int limit) {
        return Result.ok(internalRelationService.exportFriends(cursor, limit));
    }
}
