package com.im.platform.server.internal.service.impl;

import com.im.platform.common.exception.BizException;
import com.im.platform.common.exception.ErrorCode;
import com.im.platform.common.response.CursorPage;
import com.im.platform.server.friend.service.FriendService;
import com.im.platform.server.friend.vo.FriendExportVO;
import com.im.platform.server.group.service.GroupService;
import com.im.platform.server.group.vo.GroupExportVO;
import com.im.platform.server.group.vo.GroupMemberExportVO;
import com.im.platform.server.group.vo.GroupVO;
import com.im.platform.server.internal.dto.FriendRelationRequest;
import com.im.platform.server.internal.dto.InternalCreateGroupRequest;
import com.im.platform.server.internal.service.InternalRelationService;
import com.im.platform.server.user.entity.User;
import com.im.platform.server.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;

/**
 * 业务侧好友与群组管理实现。
 */
@Service
@RequiredArgsConstructor
public class InternalRelationServiceImpl implements InternalRelationService {

    private static final int STATUS_DISABLED = 1;
    private static final int DELETED = 1;

    private final UserService userService;
    private final FriendService friendService;
    private final GroupService groupService;

    @Override
    public List<String> listFriends(String externalUserId) {
        User user = requireUser(externalUserId);
        List<Long> friendIds = friendService.listFriendIds(user.getId());
        if (friendIds.isEmpty()) {
            return List.of();
        }
        return userService.listByIds(friendIds).stream()
                .map(User::getExternalUserId)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void putFriends(FriendRelationRequest request) {
        if (Objects.equals(request.getFrom().trim(), request.getTo().trim())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "好友双方不能相同");
        }
        User fromUser = requireActiveUser(request.getFrom());
        User toUser = requireActiveUser(request.getTo());
        friendService.addFriends(fromUser.getId(), toUser.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteFriends(String from, String to) {
        if (Objects.equals(from.trim(), to.trim())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "好友双方不能相同");
        }
        User fromUser = userService.getByExternalUserId(from);
        User toUser = userService.getByExternalUserId(to);
        if (fromUser == null || toUser == null) {
            return;
        }
        friendService.removeFriend(fromUser.getId(), toUser.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createGroup(InternalCreateGroupRequest request) {
        User owner = requireActiveUser(request.getOwnerExternalUserId());
        List<Long> memberIds = new ArrayList<>();
        if (request.getMemberExternalUserIds() != null) {
            LinkedHashSet<String> distinct = new LinkedHashSet<>();
            for (String externalId : request.getMemberExternalUserIds()) {
                if (externalId != null && !externalId.isBlank()
                        && !externalId.trim().equals(owner.getExternalUserId())) {
                    distinct.add(externalId.trim());
                }
            }
            for (String externalId : distinct) {
                memberIds.add(requireActiveUser(externalId).getId());
            }
        }
        GroupVO group = groupService.createForOwner(owner.getId(), request.getName(), memberIds);
        return group.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addMembers(Long groupId, List<String> externalUserIds) {
        List<Long> userIds = new ArrayList<>();
        for (String externalId : new LinkedHashSet<>(externalUserIds)) {
            userIds.add(requireActiveUser(externalId).getId());
        }
        groupService.addMembersInternal(groupId, userIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeMembers(Long groupId, List<String> externalUserIds) {
        for (String externalId : new LinkedHashSet<>(externalUserIds)) {
            User user = userService.getByExternalUserId(externalId);
            if (user != null) {
                groupService.removeMemberInternal(groupId, user.getId());
            }
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void dissolveGroup(Long groupId) {
        groupService.dissolveInternal(groupId);
    }

    @Override
    public CursorPage<GroupExportVO> exportGroups(Long cursor, int limit) {
        return groupService.exportGroups(cursor, limit);
    }

    @Override
    public CursorPage<GroupMemberExportVO> exportGroupMembers(Long groupId, Long cursor, int limit) {
        return groupService.exportGroupMembers(groupId, cursor, limit);
    }

    @Override
    public CursorPage<FriendExportVO> exportFriends(Long cursor, int limit) {
        return friendService.exportFriends(cursor, limit);
    }

    private User requireUser(String externalUserId) {
        User user = userService.getByExternalUserId(externalUserId);
        if (user == null || Integer.valueOf(DELETED).equals(user.getIsDeleted())) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return user;
    }

    private User requireActiveUser(String externalUserId) {
        User user = requireUser(externalUserId);
        if (Integer.valueOf(STATUS_DISABLED).equals(user.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "用户已被禁用");
        }
        return user;
    }
}
