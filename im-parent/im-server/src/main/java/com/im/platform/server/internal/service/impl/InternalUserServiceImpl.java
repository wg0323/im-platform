package com.im.platform.server.internal.service.impl;

import com.im.platform.common.exception.BizException;
import com.im.platform.common.exception.ErrorCode;
import com.im.platform.framework.token.TokenService;
import com.im.platform.server.chat.service.ConversationService;
import com.im.platform.server.chat.service.MessageService;
import com.im.platform.server.friend.service.FriendService;
import com.im.platform.server.group.service.GroupService;
import com.im.platform.server.internal.dto.UserUpsertRequest;
import com.im.platform.server.internal.service.InternalUserService;
import com.im.platform.server.internal.vo.InternalUserVO;
import com.im.platform.server.user.entity.User;
import com.im.platform.server.user.service.UserService;
import com.im.platform.server.user.vo.UserVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 业务侧用户同步与回收实现。
 */
@Service
@RequiredArgsConstructor
public class InternalUserServiceImpl implements InternalUserService {

    private static final int STATUS_DISABLED = 1;
    private static final int DELETED = 1;

    private final UserService userService;
    private final TokenService tokenService;
    private final FriendService friendService;
    private final GroupService groupService;
    private final MessageService messageService;
    private final ConversationService conversationService;

    @Override
    public InternalUserVO upsert(UserUpsertRequest request) {
        UserVO user = userService.upsertByExternalUserId(
                request.getExternalUserId(), request.getNickname(), request.getAvatarUrl());
        return new InternalUserVO(user.getId());
    }

    @Override
    public List<InternalUserVO> batchUpsert(List<UserUpsertRequest> requests) {
        List<InternalUserVO> results = new ArrayList<>();
        for (UserUpsertRequest request : requests) {
            results.add(upsert(request));
        }
        return results;
    }

    @Override
    public void updateStatus(String externalUserId, Integer status) {
        User user = userService.getByExternalUserId(externalUserId);
        if (user == null || Integer.valueOf(DELETED).equals(user.getIsDeleted())) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        userService.updateStatus(user.getId(), status);
        if (Integer.valueOf(STATUS_DISABLED).equals(status)) {
            tokenService.revokeAll(user.getId());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteUser(String externalUserId, boolean purge, String transferOwnerToExternalId) {
        User user = userService.getByExternalUserId(externalUserId);
        if (user == null || Integer.valueOf(DELETED).equals(user.getIsDeleted())) {
            return;
        }
        Long userId = user.getId();
        Long transferToUserId = resolveTransferTarget(transferOwnerToExternalId);

        tokenService.revokeAll(userId);
        for (Long friendId : friendService.listFriendIds(userId)) {
            friendService.removeFriend(userId, friendId);
        }
        groupService.handleUserDeletion(userId, transferToUserId);
        if (purge) {
            messageService.purgeBySender(userId);
            conversationService.removeAllMemberships(userId);
        }
        userService.markDeleted(userId);
    }

    private Long resolveTransferTarget(String transferOwnerToExternalId) {
        if (!StringUtils.hasText(transferOwnerToExternalId)) {
            return null;
        }
        User target = userService.getByExternalUserId(transferOwnerToExternalId);
        if (target == null || Integer.valueOf(DELETED).equals(target.getIsDeleted())) {
            throw new BizException(ErrorCode.PARAM_INVALID, "群主转交对象不存在");
        }
        return target.getId();
    }
}
