package com.im.platform.server.internal.controller;

import com.im.platform.common.response.CursorPage;
import com.im.platform.common.response.Result;
import com.im.platform.framework.idempotency.Idempotent;
import com.im.platform.server.group.vo.GroupExportVO;
import com.im.platform.server.group.vo.GroupMemberExportVO;
import com.im.platform.server.internal.dto.InternalCreateGroupRequest;
import com.im.platform.server.internal.dto.InternalGroupMembersRequest;
import com.im.platform.server.internal.service.InternalRelationService;
import com.im.platform.server.internal.vo.InternalGroupVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 业务侧群组管理接口。
 */
@Tag(name = "Internal 群组")
@RestController
@RequestMapping("/internal/groups")
@RequiredArgsConstructor
public class InternalGroupController {

    private static final String KEY_NOTE = "幂等键，8~128 位 [A-Za-z0-9_-]";
    private static final String DIGEST_NOTE = "请求体摘要，sha-256=:<base64>:";

    private final InternalRelationService internalRelationService;

    @Operation(summary = "业务侧建群")
    @ApiResponse(responseCode = "200", description = "返回群 ID；必须携带 Idempotency-Key，同 key 返回同一群")
    @Idempotent(scope = "internal.group.create")
    @PostMapping
    public Result<InternalGroupVO> create(
            @Parameter(description = KEY_NOTE, required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Parameter(description = DIGEST_NOTE, required = true)
            @RequestHeader(value = "Content-Digest", required = false) String contentDigest,
            @RequestBody @Valid InternalCreateGroupRequest request) {
        return Result.ok(new InternalGroupVO(internalRelationService.createGroup(request)));
    }

    @Operation(summary = "批量加人")
    @ApiResponse(responseCode = "200", description = "幂等加入")
    @Idempotent(scope = "internal.group.member.add")
    @PostMapping("/{groupId}/members:add")
    public Result<Void> addMembers(
            @Parameter(description = KEY_NOTE, required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Parameter(description = DIGEST_NOTE, required = true)
            @RequestHeader(value = "Content-Digest", required = false) String contentDigest,
            @Parameter(description = "群 ID", required = true)
            @PathVariable Long groupId,
            @RequestBody @Valid InternalGroupMembersRequest request) {
        internalRelationService.addMembers(groupId, request.getExternalUserIds());
        return Result.ok();
    }

    @Operation(summary = "批量踢人")
    @ApiResponse(responseCode = "200", description = "幂等移除")
    @Idempotent(scope = "internal.group.member.remove")
    @PostMapping("/{groupId}/members:remove")
    public Result<Void> removeMembers(
            @Parameter(description = KEY_NOTE, required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Parameter(description = DIGEST_NOTE, required = true)
            @RequestHeader(value = "Content-Digest", required = false) String contentDigest,
            @Parameter(description = "群 ID", required = true)
            @PathVariable Long groupId,
            @RequestBody @Valid InternalGroupMembersRequest request) {
        internalRelationService.removeMembers(groupId, request.getExternalUserIds());
        return Result.ok();
    }

    @Operation(summary = "解散群")
    @ApiResponse(responseCode = "200", description = "解散群并移除会话成员")
    @DeleteMapping("/{groupId}")
    public Result<Void> dissolve(@Parameter(description = "群 ID", required = true)
                                 @PathVariable Long groupId) {
        internalRelationService.dissolveGroup(groupId);
        return Result.ok();
    }

    @Operation(summary = "游标导出群信息")
    @ApiResponse(responseCode = "200", description = "按群 ID 升序的游标分页（含已解散群）")
    @GetMapping
    public Result<CursorPage<GroupExportVO>> exportGroups(
            @Parameter(description = "游标（上一页 nextCursor）") @RequestParam(required = false) Long cursor,
            @Parameter(description = "每页条数，默认 50，最大 200")
            @RequestParam(defaultValue = "50") int limit) {
        return Result.ok(internalRelationService.exportGroups(cursor, limit));
    }

    @Operation(summary = "游标导出群成员")
    @ApiResponse(responseCode = "200", description = "按群成员记录 ID 升序的游标分页")
    @GetMapping("/{groupId}/members")
    public Result<CursorPage<GroupMemberExportVO>> exportMembers(
            @Parameter(description = "群 ID", required = true) @PathVariable Long groupId,
            @Parameter(description = "游标（上一页 nextCursor）") @RequestParam(required = false) Long cursor,
            @Parameter(description = "每页条数，默认 50，最大 200")
            @RequestParam(defaultValue = "50") int limit) {
        return Result.ok(internalRelationService.exportGroupMembers(groupId, cursor, limit));
    }
}
