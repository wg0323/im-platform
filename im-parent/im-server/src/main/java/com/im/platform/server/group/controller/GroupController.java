package com.im.platform.server.group.controller;

import com.im.platform.common.response.Result;
import com.im.platform.framework.idempotency.Idempotent;
import com.im.platform.framework.security.AuthPrincipal;
import com.im.platform.server.group.dto.CreateGroupRequest;
import com.im.platform.server.group.dto.GroupMembersRequest;
import com.im.platform.server.group.dto.TransferOwnerRequest;
import com.im.platform.server.group.dto.UpdateGroupRequest;
import com.im.platform.server.group.service.GroupService;
import com.im.platform.server.group.vo.GroupMemberVO;
import com.im.platform.server.group.vo.GroupVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 群接口。
 */
@Tag(name = "群")
@RestController
@RequestMapping("/api/groups")
@RequiredArgsConstructor
public class GroupController {

    private static final String KEY_NOTE = "幂等键，8~128 位 [A-Za-z0-9_-]";
    private static final String DIGEST_NOTE = "请求体摘要，sha-256=:<base64>:";

    private final GroupService groupService;

    @Operation(summary = "创建群聊")
    @ApiResponse(responseCode = "200", description = "创建成功，返回群信息；同 key 重放返回首次结果")
    @Idempotent(scope = "group.create")
    @PostMapping
    public Result<GroupVO> create(
            @Parameter(description = KEY_NOTE, required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Parameter(description = DIGEST_NOTE, required = true)
            @RequestHeader(value = "Content-Digest", required = false) String contentDigest,
            @RequestBody @Valid CreateGroupRequest request,
            @AuthenticationPrincipal AuthPrincipal authUser) {
        return Result.ok(groupService.create(authUser.userId(), request));
    }

    @Operation(summary = "群详情")
    @ApiResponse(responseCode = "200", description = "群信息与成员列表")
    @GetMapping("/{id}")
    public Result<GroupVO> detail(
            @Parameter(description = "群 ID", required = true)
            @PathVariable Long id,
            @AuthenticationPrincipal AuthPrincipal authUser) {
        return Result.ok(groupService.detail(authUser.userId(), id));
    }

    @Operation(summary = "修改群资料")
    @ApiResponse(responseCode = "200", description = "仅群主可修改群名与群头像；同 key 重放返回首次结果")
    @Idempotent(scope = "group.update")
    @PutMapping("/{id}")
    public Result<GroupVO> update(
            @Parameter(description = KEY_NOTE, required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Parameter(description = DIGEST_NOTE, required = true)
            @RequestHeader(value = "Content-Digest", required = false) String contentDigest,
            @Parameter(description = "群 ID", required = true)
            @PathVariable Long id,
            @RequestBody @Valid UpdateGroupRequest request,
            @AuthenticationPrincipal AuthPrincipal authUser) {
        return Result.ok(groupService.updateProfile(authUser.userId(), id, request));
    }

    @Operation(summary = "群成员列表")
    @ApiResponse(responseCode = "200", description = "群成员列表")
    @GetMapping("/{id}/members")
    public Result<List<GroupMemberVO>> members(
            @Parameter(description = "群 ID", required = true)
            @PathVariable Long id,
            @AuthenticationPrincipal AuthPrincipal authUser) {
        return Result.ok(groupService.detail(authUser.userId(), id).getMembers());
    }

    @Operation(summary = "拉人入群")
    @ApiResponse(responseCode = "200", description = "仅群成员可操作；同 key 重放返回首次结果")
    @Idempotent(scope = "group.member.add")
    @PostMapping("/{id}/members")
    public Result<Void> addMembers(
            @Parameter(description = KEY_NOTE, required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Parameter(description = DIGEST_NOTE, required = true)
            @RequestHeader(value = "Content-Digest", required = false) String contentDigest,
            @Parameter(description = "群 ID", required = true)
            @PathVariable Long id,
            @RequestBody @Valid GroupMembersRequest request,
            @AuthenticationPrincipal AuthPrincipal authUser) {
        groupService.addMembers(authUser.userId(), id, request.getUserIds());
        return Result.ok();
    }

    @Operation(summary = "移出群成员")
    @ApiResponse(responseCode = "200", description = "群主踢人或本人退群；群主不能直接退群")
    @DeleteMapping("/{id}/members/{userId}")
    public Result<Void> removeMember(
            @Parameter(description = "群 ID", required = true)
            @PathVariable Long id,
            @Parameter(description = "目标用户 ID", required = true)
            @PathVariable Long userId,
            @AuthenticationPrincipal AuthPrincipal authUser) {
        groupService.removeMember(authUser.userId(), id, userId);
        return Result.ok();
    }

    @Operation(summary = "转让群主")
    @ApiResponse(responseCode = "200", description = "仅群主可操作；同 key 重放返回首次结果")
    @Idempotent(scope = "group.owner.transfer")
    @PostMapping("/{id}/owner")
    public Result<Void> transferOwner(
            @Parameter(description = KEY_NOTE, required = true)
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Parameter(description = DIGEST_NOTE, required = true)
            @RequestHeader(value = "Content-Digest", required = false) String contentDigest,
            @Parameter(description = "群 ID", required = true)
            @PathVariable Long id,
            @RequestBody @Valid TransferOwnerRequest request,
            @AuthenticationPrincipal AuthPrincipal authUser) {
        groupService.transferOwner(authUser.userId(), id, request.getNewOwnerUserId());
        return Result.ok();
    }

    @Operation(summary = "解散群")
    @ApiResponse(responseCode = "200", description = "仅群主可解散")
    @DeleteMapping("/{id}")
    public Result<Void> dissolve(
            @Parameter(description = "群 ID", required = true)
            @PathVariable Long id,
            @AuthenticationPrincipal AuthPrincipal authUser) {
        groupService.dissolve(authUser.userId(), id);
        return Result.ok();
    }
}
