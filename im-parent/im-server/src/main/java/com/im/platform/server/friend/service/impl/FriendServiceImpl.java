package com.im.platform.server.friend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.im.platform.common.exception.BizException;
import com.im.platform.common.exception.ErrorCode;
import com.im.platform.common.util.BeanUtils;
import com.im.platform.server.chat.service.ConversationService;
import com.im.platform.server.friend.dto.SendFriendRequestRequest;
import com.im.platform.server.friend.entity.FriendRequest;
import com.im.platform.server.friend.entity.Friendship;
import com.im.platform.server.friend.mapper.FriendRequestMapper;
import com.im.platform.server.friend.mapper.FriendshipMapper;
import com.im.platform.server.friend.service.FriendService;
import com.im.platform.server.friend.vo.FriendRequestVO;
import com.im.platform.common.response.CursorPage;
import com.im.platform.server.friend.vo.FriendExportVO;
import com.im.platform.server.friend.vo.FriendVO;
import com.im.platform.server.user.entity.User;
import com.im.platform.server.user.service.UserService;
import com.im.platform.server.user.vo.UserVO;
import com.im.platform.server.ws.protocol.WsProtocol;
import com.im.platform.server.webhook.service.WebhookOutboxService;
import com.im.platform.server.ws.service.WsEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 好友服务实现。
 */
@Service
@RequiredArgsConstructor
public class FriendServiceImpl implements FriendService {

    private static final int STATUS_PENDING = 0;
    private static final int STATUS_ACCEPTED = 1;
    private static final int STATUS_DISABLED = 1;
    private static final int MAX_APPLY_MESSAGE_LENGTH = 128;

    private final FriendRequestMapper friendRequestMapper;
    private final FriendshipMapper friendshipMapper;
    private final UserService userService;
    private final ConversationService conversationService;
    private final WsEventPublisher eventPublisher;
    private final WebhookOutboxService webhookOutboxService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void sendRequest(Long fromUserId, SendFriendRequestRequest request) {
        Long toUserId = request.getToUserId();
        if (Objects.equals(fromUserId, toUserId)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "不能添加自己为好友");
        }
        User toUser = requireTargetUser(toUserId);
        if (areFriends(fromUserId, toUserId)) {
            throw new BizException(ErrorCode.CONFLICT, "已经是好友");
        }
        FriendRequest reverse = friendRequestMapper.selectOne(new LambdaQueryWrapper<FriendRequest>()
                .eq(FriendRequest::getFromUserId, toUserId)
                .eq(FriendRequest::getToUserId, fromUserId)
                .eq(FriendRequest::getStatus, STATUS_PENDING));
        if (reverse != null) {
            throw new BizException(ErrorCode.CONFLICT, "对方已向你发送好友申请");
        }

        String applyMessage = StringUtils.hasText(request.getMessage())
                ? request.getMessage() : "";
        if (applyMessage.length() > MAX_APPLY_MESSAGE_LENGTH) {
            throw new BizException(ErrorCode.PARAM_INVALID, "申请附言不能超过 128 个字符");
        }
        FriendRequest existing = friendRequestMapper.selectOne(new LambdaQueryWrapper<FriendRequest>()
                .eq(FriendRequest::getFromUserId, fromUserId)
                .eq(FriendRequest::getToUserId, toUserId));
        LocalDateTime now = LocalDateTime.now();
        if (existing != null) {
            if (Integer.valueOf(STATUS_ACCEPTED).equals(existing.getStatus())) {
                throw new BizException(ErrorCode.CONFLICT, "已经是好友");
            }
            if (Integer.valueOf(STATUS_PENDING).equals(existing.getStatus())) {
                throw new BizException(ErrorCode.CONFLICT, "申请已发送，等待对方处理");
            }
            existing.setStatus(STATUS_PENDING);
            existing.setApplyMessage(applyMessage);
            existing.setUpdateTime(now);
            friendRequestMapper.updateById(existing);
            publishFriendRequest(existing, fromUserId, toUser);
            publishFriendRequestedWebhook(existing, fromUserId, toUser);
            return;
        }

        FriendRequest requestEntity = new FriendRequest();
        requestEntity.setFromUserId(fromUserId);
        requestEntity.setToUserId(toUserId);
        requestEntity.setApplyMessage(applyMessage);
        requestEntity.setStatus(STATUS_PENDING);
        requestEntity.setCreateTime(now);
        requestEntity.setUpdateTime(now);
        friendRequestMapper.insert(requestEntity);
        publishFriendRequest(requestEntity, fromUserId, toUser);
        publishFriendRequestedWebhook(requestEntity, fromUserId, toUser);
    }

    @Override
    public List<FriendRequestVO> listRequests(Long userId, String type) {
        boolean outgoing = "outgoing".equalsIgnoreCase(type);
        LambdaQueryWrapper<FriendRequest> wrapper = new LambdaQueryWrapper<FriendRequest>()
                .eq(outgoing ? FriendRequest::getFromUserId : FriendRequest::getToUserId, userId)
                .orderByDesc(FriendRequest::getCreateTime);
        List<FriendRequest> requests = friendRequestMapper.selectList(wrapper);
        if (requests.isEmpty()) {
            return List.of();
        }
        Set<Long> userIds = requests.stream()
                .flatMap(request -> java.util.stream.Stream.of(request.getFromUserId(), request.getToUserId()))
                .collect(Collectors.toSet());
        Map<Long, User> users = userService.listByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return requests.stream()
                .map(request -> toVO(request, users.get(request.getFromUserId()), users.get(request.getToUserId())))
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void accept(Long userId, Long requestId) {
        LocalDateTime now = LocalDateTime.now();
        int updated = friendRequestMapper.accept(requestId, userId, now);
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "申请不存在或已处理");
        }
        FriendRequest request = friendRequestMapper.selectById(requestId);
        if (request == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "申请不存在");
        }
        insertFriendshipBothWays(userId, request.getFromUserId(), now);
        conversationService.getOrCreateSingle(userId, request.getFromUserId());
        publishFriendChangedBothWays(userId, request.getFromUserId(), WsProtocol.ACTION_CREATED);
        publishFriendRelationWebhook(userId, request.getFromUserId(), "friend.accepted");
    }

    @Override
    public void reject(Long userId, Long requestId) {
        int updated = friendRequestMapper.reject(requestId, userId, LocalDateTime.now());
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "申请不存在或已处理");
        }
    }

    @Override
    public List<FriendVO> listFriends(Long userId) {
        List<Friendship> friendships = friendshipMapper.selectList(
                new LambdaQueryWrapper<Friendship>().eq(Friendship::getUserId, userId));
        if (friendships.isEmpty()) {
            return List.of();
        }
        Set<Long> friendIds = friendships.stream()
                .map(Friendship::getFriendId)
                .collect(Collectors.toSet());
        Map<Long, User> users = userService.listByIds(friendIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return friendships.stream()
                .map(friendship -> toVO(friendship, users.get(friendship.getFriendId())))
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(FriendVO::getNickname,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    @Override
    public List<Long> listFriendIds(Long userId) {
        return friendshipMapper.selectFriendIds(userId);
    }

    @Override
    public boolean areFriends(Long userId, Long otherUserId) {
        if (userId == null || otherUserId == null) {
            return false;
        }
        return friendshipMapper.selectCount(new LambdaQueryWrapper<Friendship>()
                .eq(Friendship::getUserId, userId)
                .eq(Friendship::getFriendId, otherUserId)) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean addFriends(Long userId, Long friendId) {
        if (userId == null || friendId == null || Objects.equals(userId, friendId)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "好友双方不能为空且不能相同");
        }
        requireTargetUser(userId);
        requireTargetUser(friendId);
        if (areFriends(userId, friendId)) {
            return false;
        }
        insertFriendshipBothWays(userId, friendId, LocalDateTime.now());
        publishFriendChangedBothWays(userId, friendId, WsProtocol.ACTION_CREATED);
        publishFriendRelationWebhook(userId, friendId, "friend.accepted");
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean removeFriend(Long userId, Long friendId) {
        if (userId == null || friendId == null || Objects.equals(userId, friendId)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "好友双方不能为空且不能相同");
        }
        int removed = friendshipMapper.delete(new LambdaQueryWrapper<Friendship>()
                .and(wrapper -> wrapper
                        .eq(Friendship::getUserId, userId).eq(Friendship::getFriendId, friendId))
                .or(wrapper -> wrapper
                        .eq(Friendship::getUserId, friendId).eq(Friendship::getFriendId, userId)));
        if (removed == 0) {
            return false;
        }
        publishFriendChangedBothWays(userId, friendId, WsProtocol.ACTION_REMOVED);
        publishFriendRelationWebhook(userId, friendId, "friend.removed");
        return true;
    }

    @Override
    public CursorPage<FriendExportVO> exportFriends(Long cursor, int limit) {
        int pageSize = Math.max(1, Math.min(limit <= 0 ? 50 : limit, 200));
        LambdaQueryWrapper<Friendship> wrapper = new LambdaQueryWrapper<Friendship>()
                .gt(cursor != null, Friendship::getId, cursor)
                .orderByAsc(Friendship::getId)
                .last("LIMIT " + (pageSize + 1));
        List<Friendship> rows = friendshipMapper.selectList(wrapper);
        boolean hasMore = rows.size() > pageSize;
        List<Friendship> page = hasMore ? rows.subList(0, pageSize) : rows;
        Set<Long> userIds = page.stream()
                .flatMap(row -> java.util.stream.Stream.of(row.getUserId(), row.getFriendId()))
                .collect(Collectors.toSet());
        Map<Long, String> externalIds = userIds.isEmpty() ? Map.of()
                : userService.listByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getExternalUserId));
        List<FriendExportVO> items = new ArrayList<>();
        for (Friendship row : page) {
            FriendExportVO vo = new FriendExportVO();
            vo.setId(row.getId());
            vo.setFromExternalUserId(externalIds.get(row.getUserId()));
            vo.setToExternalUserId(externalIds.get(row.getFriendId()));
            items.add(vo);
        }
        Long nextCursor = hasMore ? page.get(page.size() - 1).getId() : null;
        return new CursorPage<>(items, nextCursor);
    }

    private void publishFriendRequestedWebhook(FriendRequest request, Long fromUserId, User toUser) {
        User fromUser = userService.getById(fromUserId);
        Map<String, Object> data = new HashMap<>();
        data.put("requestId", request.getId());
        data.put("fromExternalUserId", fromUser == null ? null : fromUser.getExternalUserId());
        data.put("toExternalUserId", toUser.getExternalUserId());
        data.put("applyMessage", request.getApplyMessage());
        webhookOutboxService.enqueue("friend.requested", data);
    }

    private void publishFriendRelationWebhook(Long userId, Long peerId, String eventType) {
        User user = userService.getById(userId);
        User peer = userService.getById(peerId);
        Map<String, Object> data = new HashMap<>();
        data.put("fromExternalUserId", user == null ? null : user.getExternalUserId());
        data.put("toExternalUserId", peer == null ? null : peer.getExternalUserId());
        webhookOutboxService.enqueue(eventType, data);
    }

    private User requireTargetUser(Long userId) {
        User user = userId == null ? null : userService.getById(userId);
        if (user == null || Integer.valueOf(1).equals(user.getIsDeleted())) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        if (Integer.valueOf(STATUS_DISABLED).equals(user.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "用户已被禁用");
        }
        return user;
    }

    private void insertFriendshipBothWays(Long userId, Long otherUserId, LocalDateTime now) {
        friendshipMapper.insertIgnore(IdWorker.getId(), userId, otherUserId, "", now);
        friendshipMapper.insertIgnore(IdWorker.getId(), otherUserId, userId, "", now);
    }

    private void publishFriendChangedBothWays(Long userId, Long otherUserId, String action) {
        eventPublisher.publishFriendChanged(List.of(userId), otherUserId, action);
        eventPublisher.publishFriendChanged(List.of(otherUserId), userId, action);
    }

    private void publishFriendRequest(FriendRequest request, Long fromUserId, User toUser) {
        User fromUser = userService.getById(fromUserId);
        eventPublisher.publishFriendRequest(toUser.getId(), toVO(request, fromUser, toUser));
    }

    private FriendRequestVO toVO(FriendRequest request, User from, User to) {
        FriendRequestVO vo = BeanUtils.toBean(request, FriendRequestVO.class);
        vo.setFromUser(from == null ? null : BeanUtils.toBean(from, UserVO.class));
        vo.setToUser(to == null ? null : BeanUtils.toBean(to, UserVO.class));
        return vo;
    }

    private FriendVO toVO(Friendship friendship, User user) {
        if (user == null) {
            return null;
        }
        FriendVO vo = new FriendVO();
        vo.setUserId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setAvatarUrl(user.getAvatarUrl());
        vo.setSignature(user.getSignature());
        vo.setRemark(friendship.getRemark());
        return vo;
    }
}
