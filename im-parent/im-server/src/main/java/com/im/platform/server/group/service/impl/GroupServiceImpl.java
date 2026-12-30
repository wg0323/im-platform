package com.im.platform.server.group.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.im.platform.common.exception.BizException;
import com.im.platform.common.exception.ErrorCode;
import com.im.platform.server.chat.entity.Conversation;
import com.im.platform.server.chat.service.ConversationService;
import com.im.platform.server.chat.service.MessageService;
import com.im.platform.server.chat.vo.MessageVO;
import com.im.platform.server.group.dto.CreateGroupRequest;
import com.im.platform.server.group.dto.UpdateGroupRequest;
import com.im.platform.server.group.entity.ChatGroup;
import com.im.platform.server.group.entity.GroupMember;
import com.im.platform.server.group.mapper.ChatGroupMapper;
import com.im.platform.server.group.mapper.GroupMemberMapper;
import com.im.platform.server.group.service.GroupService;
import com.im.platform.common.response.CursorPage;
import com.im.platform.server.group.vo.GroupExportVO;
import com.im.platform.server.group.vo.GroupMemberExportVO;
import com.im.platform.server.group.vo.GroupMemberVO;
import com.im.platform.server.group.vo.GroupVO;
import com.im.platform.server.media.service.MediaService;
import com.im.platform.server.user.entity.User;
import com.im.platform.server.user.service.UserService;
import com.im.platform.server.webhook.service.WebhookOutboxService;
import com.im.platform.server.ws.protocol.WsProtocol;
import com.im.platform.server.ws.service.WsEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 群服务实现。
 */
@Service
@RequiredArgsConstructor
public class GroupServiceImpl implements GroupService {

    private static final int ROLE_MEMBER = 0;
    private static final int ROLE_OWNER = 1;
    private static final int MAX_MEMBER_COUNT = 200;
    private static final int STATUS_DISABLED = 1;
    private static final int DELETED = 1;
    private static final int ACTIVE = 0;
    private static final int MAX_NAME_LENGTH = 64;

    private final ChatGroupMapper chatGroupMapper;
    private final GroupMemberMapper groupMemberMapper;
    private final UserService userService;
    private final ConversationService conversationService;
    private final MessageService messageService;
    private final MediaService mediaService;
    private final WsEventPublisher eventPublisher;
    private final WebhookOutboxService webhookOutboxService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public GroupVO create(Long ownerId, CreateGroupRequest request) {
        if (request.getMemberIds() == null || request.getMemberIds().isEmpty()) {
            throw new BizException(ErrorCode.PARAM_INVALID, "至少选择一位成员");
        }
        return createForOwner(ownerId, request.getName(), request.getMemberIds());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public GroupVO createForOwner(Long ownerId, String name, List<Long> memberIds) {
        String groupName = normalizeName(name, true);
        userService.requireUser(ownerId);
        List<Long> distinctMembers = distinctMembers(memberIds, ownerId);
        validateUsers(distinctMembers);
        if (distinctMembers.size() + 1 > MAX_MEMBER_COUNT) {
            throw new BizException(ErrorCode.PARAM_INVALID, "群成员不能超过 200 人");
        }

        LocalDateTime now = LocalDateTime.now();
        ChatGroup group = new ChatGroup();
        group.setName(groupName);
        group.setOwnerId(ownerId);
        group.setMemberCount(distinctMembers.size() + 1);
        group.setIsDeleted(ACTIVE);
        group.setCreateTime(now);
        group.setUpdateTime(now);
        if (chatGroupMapper.insert(group) == 0) {
            throw new BizException(ErrorCode.SYSTEM_ERROR, "群创建失败");
        }

        addMemberRow(group.getId(), ownerId, ROLE_OWNER, now);
        for (Long memberId : distinctMembers) {
            addMemberRow(group.getId(), memberId, ROLE_MEMBER, now);
        }

        List<Long> conversationMembers = new ArrayList<>();
        conversationMembers.add(ownerId);
        conversationMembers.addAll(distinctMembers);
        Conversation conversation = conversationService.createGroupConversation(
                group.getId(), conversationMembers);
        MessageVO systemMessage = messageService.appendSystem(conversation.getId(), "群聊已创建");
        conversationService.markRead(ownerId, conversation.getId(), systemMessage.getSeq());
        publishGroupChanged(conversationMembers, group.getId(), WsProtocol.ACTION_CREATED);
        publishGroupCreatedWebhook(group, ownerId, distinctMembers);
        return detail(ownerId, group.getId());
    }

    @Override
    public GroupVO detail(Long userId, Long groupId) {
        ChatGroup group = requireGroup(groupId);
        requireMemberRow(groupId, userId);

        List<GroupMember> members = groupMemberMapper.selectList(
                new LambdaQueryWrapper<GroupMember>().eq(GroupMember::getGroupId, groupId));
        Set<Long> userIds = members.stream()
                .map(GroupMember::getUserId)
                .collect(Collectors.toSet());
        Map<Long, User> users = userService.listByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));

        List<GroupMemberVO> memberVOs = members.stream()
                .map(member -> toVO(member, users.get(member.getUserId())))
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(GroupMemberVO::getRole).reversed()
                        .thenComparing(GroupMemberVO::getNickname,
                                Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();

        GroupVO vo = new GroupVO();
        vo.setId(group.getId());
        vo.setName(group.getName());
        vo.setAvatarFileId(group.getAvatarFileId());
        vo.setOwnerId(group.getOwnerId());
        vo.setMemberCount(group.getMemberCount());
        vo.setCreateTime(group.getCreateTime());
        vo.setMembers(memberVOs);
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public GroupVO updateProfile(Long ownerId, Long groupId, UpdateGroupRequest request) {
        ChatGroup group = requireGroup(groupId);
        requireOwner(group, ownerId);
        String newName = request.getName() == null ? null : normalizeName(request.getName(), true);
        Long avatarFileId = request.getAvatarFileId();
        if (avatarFileId != null && !mediaService.existsOwned(avatarFileId, ownerId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "群头像文件不存在或不属于当前用户");
        }
        boolean changed = false;
        if (newName != null && !newName.equals(group.getName())) {
            group.setName(newName);
            changed = true;
        }
        if (avatarFileId != null && !avatarFileId.equals(group.getAvatarFileId())) {
            group.setAvatarFileId(avatarFileId);
            changed = true;
        }
        if (!changed) {
            return detail(ownerId, groupId);
        }
        group.setUpdateTime(LocalDateTime.now());
        chatGroupMapper.updateById(group);
        appendGroupSystemMessage(groupId, "群资料已更新");
        publishGroupChanged(memberIds(groupId), groupId, WsProtocol.ACTION_UPDATED);
        Map<String, Object> data = new HashMap<>();
        data.put("groupId", groupId);
        data.put("name", group.getName());
        data.put("avatarFileId", group.getAvatarFileId());
        webhookOutboxService.enqueue("group.updated", data);
        return detail(ownerId, groupId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addMembers(Long operatorId, Long groupId, List<Long> userIds) {
        requireGroup(groupId);
        requireMemberRow(groupId, operatorId);
        addMembersInternal(groupId, userIds);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addMembersInternal(Long groupId, List<Long> userIds) {
        ChatGroup group = requireGroup(groupId);
        List<Long> candidates = distinctMembers(userIds, null);
        if (candidates.isEmpty()) {
            return;
        }
        Set<Long> existing = memberIds(groupId);
        List<Long> toAdd = candidates.stream().filter(id -> !existing.contains(id)).toList();
        if (toAdd.isEmpty()) {
            return;
        }
        validateUsers(toAdd);
        if (existing.size() + toAdd.size() > MAX_MEMBER_COUNT) {
            throw new BizException(ErrorCode.PARAM_INVALID, "群成员不能超过 200 人");
        }
        LocalDateTime now = LocalDateTime.now();
        for (Long userId : toAdd) {
            addMemberRow(groupId, userId, ROLE_MEMBER, now);
        }
        group.setMemberCount(existing.size() + toAdd.size());
        group.setUpdateTime(now);
        chatGroupMapper.updateById(group);

        Conversation conversation = conversationService.getGroupConversation(groupId);
        if (conversation != null) {
            conversationService.addMembers(conversation.getId(), toAdd);
            messageService.appendSystem(conversation.getId(), "新成员加入群聊");
        }
        publishGroupChanged(memberIds(groupId), groupId, WsProtocol.ACTION_JOINED);
        List<User> addedUsers = userService.listByIds(toAdd);
        Map<String, Object> data = new HashMap<>();
        data.put("groupId", groupId);
        data.put("externalUserIds", addedUsers.stream().map(User::getExternalUserId).toList());
        webhookOutboxService.enqueue("group.member.joined", data);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeMember(Long operatorId, Long groupId, Long targetUserId) {
        ChatGroup group = requireGroup(groupId);
        requireMemberRow(groupId, operatorId);
        if (Objects.equals(operatorId, targetUserId)) {
            if (Objects.equals(group.getOwnerId(), operatorId)) {
                throw new BizException(ErrorCode.FORBIDDEN, "群主不能直接退群，请先转让或解散");
            }
            removeMemberInternal(groupId, targetUserId);
            return;
        }
        requireOwner(group, operatorId);
        removeMemberInternal(groupId, targetUserId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeMemberInternal(Long groupId, Long userId) {
        ChatGroup group = requireGroup(groupId);
        GroupMember member = findMemberRow(groupId, userId);
        if (member == null) {
            return;
        }
        groupMemberMapper.deleteById(member.getId());
        Set<Long> remaining = memberIds(groupId);
        group.setMemberCount(remaining.size());
        group.setUpdateTime(LocalDateTime.now());
        chatGroupMapper.updateById(group);

        Conversation conversation = conversationService.getGroupConversation(groupId);
        if (conversation != null) {
            conversationService.removeMember(conversation.getId(), userId);
            messageService.appendSystem(conversation.getId(), "成员退出群聊");
        }
        publishGroupChanged(remaining, groupId, WsProtocol.ACTION_LEFT);
        User removedUser = userService.getById(userId);
        Map<String, Object> data = new HashMap<>();
        data.put("groupId", groupId);
        data.put("externalUserId", removedUser == null ? null : removedUser.getExternalUserId());
        webhookOutboxService.enqueue("group.member.left", data);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void transferOwner(Long ownerId, Long groupId, Long newOwnerId) {
        ChatGroup group = requireGroup(groupId);
        requireOwner(group, ownerId);
        if (newOwnerId == null || Objects.equals(ownerId, newOwnerId)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "新群主不能是当前群主");
        }
        GroupMember newOwner = findMemberRow(groupId, newOwnerId);
        if (newOwner == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "新群主必须是群成员");
        }
        GroupMember oldOwner = findMemberRow(groupId, ownerId);
        LocalDateTime now = LocalDateTime.now();
        if (oldOwner != null) {
            oldOwner.setRole(ROLE_MEMBER);
            oldOwner.setUpdateTime(now);
            groupMemberMapper.updateById(oldOwner);
        }
        newOwner.setRole(ROLE_OWNER);
        newOwner.setUpdateTime(now);
        groupMemberMapper.updateById(newOwner);
        group.setOwnerId(newOwnerId);
        group.setUpdateTime(now);
        chatGroupMapper.updateById(group);
        appendGroupSystemMessage(groupId, "群主已转让");
        publishGroupChanged(memberIds(groupId), groupId, WsProtocol.ACTION_TRANSFERRED);
        User newOwnerUser = userService.getById(newOwnerId);
        Map<String, Object> data = new HashMap<>();
        data.put("groupId", groupId);
        data.put("ownerExternalUserId", newOwnerUser == null ? null : newOwnerUser.getExternalUserId());
        webhookOutboxService.enqueue("group.updated", data);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void dissolve(Long ownerId, Long groupId) {
        ChatGroup group = requireGroup(groupId);
        requireOwner(group, ownerId);
        dissolveInternal(groupId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void dissolveInternal(Long groupId) {
        ChatGroup group = requireGroup(groupId);
        Set<Long> members = memberIds(groupId);
        Conversation conversation = conversationService.getGroupConversation(groupId);
        if (conversation != null) {
            messageService.appendSystem(conversation.getId(), "群已解散");
            for (Long userId : members) {
                conversationService.removeMember(conversation.getId(), userId);
            }
        }
        groupMemberMapper.delete(new LambdaQueryWrapper<GroupMember>().eq(GroupMember::getGroupId, groupId));
        group.setIsDeleted(DELETED);
        group.setMemberCount(0);
        group.setUpdateTime(LocalDateTime.now());
        chatGroupMapper.updateById(group);
        publishGroupChanged(members, groupId, WsProtocol.ACTION_DISSOLVED);
        webhookOutboxService.enqueue("group.dissolved", Map.of("groupId", groupId));
    }

    @Override
    public void handleUserDeletion(Long userId, Long transferOwnerToUserId) {
        List<ChatGroup> owned = chatGroupMapper.selectList(new LambdaQueryWrapper<ChatGroup>()
                .eq(ChatGroup::getOwnerId, userId)
                .eq(ChatGroup::getIsDeleted, ACTIVE));
        for (ChatGroup group : owned) {
            boolean canTransfer = transferOwnerToUserId != null
                    && !Objects.equals(transferOwnerToUserId, userId)
                    && findMemberRow(group.getId(), transferOwnerToUserId) != null;
            if (canTransfer) {
                transferOwnerInternal(group.getId(), transferOwnerToUserId);
            } else {
                dissolveInternal(group.getId());
            }
        }
        List<GroupMember> memberships = groupMemberMapper.selectList(
                new LambdaQueryWrapper<GroupMember>().eq(GroupMember::getUserId, userId));
        for (GroupMember membership : memberships) {
            ChatGroup group = chatGroupMapper.selectById(membership.getGroupId());
            if (group != null && !Integer.valueOf(DELETED).equals(group.getIsDeleted())) {
                removeMemberInternal(group.getId(), userId);
            }
        }
    }

    @Override
    public CursorPage<GroupExportVO> exportGroups(Long cursor, int limit) {
        int pageSize = Math.max(1, Math.min(limit <= 0 ? 50 : limit, 200));
        List<ChatGroup> rows = chatGroupMapper.selectList(new LambdaQueryWrapper<ChatGroup>()
                .gt(cursor != null, ChatGroup::getId, cursor)
                .orderByAsc(ChatGroup::getId)
                .last("LIMIT " + (pageSize + 1)));
        boolean hasMore = rows.size() > pageSize;
        List<ChatGroup> page = hasMore ? rows.subList(0, pageSize) : rows;
        Set<Long> ownerIds = page.stream().map(ChatGroup::getOwnerId).collect(Collectors.toSet());
        Map<Long, String> externalIds = ownerIds.isEmpty() ? Map.of()
                : userService.listByIds(ownerIds).stream()
                .collect(Collectors.toMap(User::getId, User::getExternalUserId));
        List<GroupExportVO> items = new ArrayList<>();
        for (ChatGroup group : page) {
            GroupExportVO vo = new GroupExportVO();
            vo.setId(group.getId());
            vo.setName(group.getName());
            vo.setOwnerExternalUserId(externalIds.get(group.getOwnerId()));
            vo.setMemberCount(group.getMemberCount());
            vo.setIsDeleted(group.getIsDeleted());
            items.add(vo);
        }
        Long nextCursor = hasMore ? page.get(page.size() - 1).getId() : null;
        return new CursorPage<>(items, nextCursor);
    }

    @Override
    public CursorPage<GroupMemberExportVO> exportGroupMembers(Long groupId, Long cursor, int limit) {
        int pageSize = Math.max(1, Math.min(limit <= 0 ? 50 : limit, 200));
        List<GroupMember> rows = groupMemberMapper.selectList(new LambdaQueryWrapper<GroupMember>()
                .eq(GroupMember::getGroupId, groupId)
                .gt(cursor != null, GroupMember::getId, cursor)
                .orderByAsc(GroupMember::getId)
                .last("LIMIT " + (pageSize + 1)));
        boolean hasMore = rows.size() > pageSize;
        List<GroupMember> page = hasMore ? rows.subList(0, pageSize) : rows;
        Set<Long> userIds = page.stream().map(GroupMember::getUserId).collect(Collectors.toSet());
        Map<Long, String> externalIds = userIds.isEmpty() ? Map.of()
                : userService.listByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getExternalUserId));
        List<GroupMemberExportVO> items = new ArrayList<>();
        for (GroupMember member : page) {
            GroupMemberExportVO vo = new GroupMemberExportVO();
            vo.setId(member.getId());
            vo.setGroupId(member.getGroupId());
            vo.setExternalUserId(externalIds.get(member.getUserId()));
            vo.setRole(member.getRole());
            items.add(vo);
        }
        Long nextCursor = hasMore ? page.get(page.size() - 1).getId() : null;
        return new CursorPage<>(items, nextCursor);
    }

    private void transferOwnerInternal(Long groupId, Long newOwnerId) {
        ChatGroup group = requireGroup(groupId);
        GroupMember newOwner = findMemberRow(groupId, newOwnerId);
        if (newOwner == null) {
            throw new BizException(ErrorCode.PARAM_INVALID, "新群主必须是群成员");
        }
        GroupMember oldOwner = findMemberRow(groupId, group.getOwnerId());
        LocalDateTime now = LocalDateTime.now();
        if (oldOwner != null) {
            oldOwner.setRole(ROLE_MEMBER);
            oldOwner.setUpdateTime(now);
            groupMemberMapper.updateById(oldOwner);
        }
        newOwner.setRole(ROLE_OWNER);
        newOwner.setUpdateTime(now);
        groupMemberMapper.updateById(newOwner);
        group.setOwnerId(newOwnerId);
        group.setUpdateTime(now);
        chatGroupMapper.updateById(group);
        appendGroupSystemMessage(groupId, "群主已转让");
        publishGroupChanged(memberIds(groupId), groupId, WsProtocol.ACTION_TRANSFERRED);
        User newOwnerUser = userService.getById(newOwnerId);
        Map<String, Object> data = new HashMap<>();
        data.put("groupId", groupId);
        data.put("ownerExternalUserId", newOwnerUser == null ? null : newOwnerUser.getExternalUserId());
        webhookOutboxService.enqueue("group.updated", data);
    }

    private void publishGroupCreatedWebhook(ChatGroup group, Long ownerId, List<Long> memberIds) {
        List<Long> allIds = new ArrayList<>();
        allIds.add(ownerId);
        allIds.addAll(memberIds);
        Map<Long, String> externalIds = userService.listByIds(allIds).stream()
                .collect(Collectors.toMap(User::getId, User::getExternalUserId));
        Map<String, Object> data = new HashMap<>();
        data.put("groupId", group.getId());
        data.put("name", group.getName());
        data.put("ownerExternalUserId", externalIds.get(ownerId));
        data.put("memberExternalUserIds", memberIds.stream().map(externalIds::get).toList());
        webhookOutboxService.enqueue("group.created", data);
    }

    private ChatGroup requireGroup(Long groupId) {
        ChatGroup group = groupId == null ? null : chatGroupMapper.selectById(groupId);
        if (group == null || Integer.valueOf(DELETED).equals(group.getIsDeleted())) {
            throw new BizException(ErrorCode.NOT_FOUND, "群不存在");
        }
        return group;
    }

    private GroupMember findMemberRow(Long groupId, Long userId) {
        return groupMemberMapper.selectOne(new LambdaQueryWrapper<GroupMember>()
                .eq(GroupMember::getGroupId, groupId)
                .eq(GroupMember::getUserId, userId));
    }

    private void requireMemberRow(Long groupId, Long userId) {
        if (findMemberRow(groupId, userId) == null) {
            throw new BizException(ErrorCode.FORBIDDEN, "不是该群成员");
        }
    }

    private void requireOwner(ChatGroup group, Long userId) {
        if (!Objects.equals(group.getOwnerId(), userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅群主可执行该操作");
        }
    }

    private Set<Long> memberIds(Long groupId) {
        return groupMemberMapper.selectList(new LambdaQueryWrapper<GroupMember>()
                        .eq(GroupMember::getGroupId, groupId))
                .stream()
                .map(GroupMember::getUserId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private List<Long> distinctMembers(List<Long> memberIds, Long excludeUserId) {
        if (memberIds == null) {
            return List.of();
        }
        return memberIds.stream()
                .filter(Objects::nonNull)
                .filter(id -> !Objects.equals(id, excludeUserId))
                .distinct()
                .toList();
    }

    private void validateUsers(List<Long> userIds) {
        if (userIds.isEmpty()) {
            return;
        }
        List<User> users = userService.listByIds(userIds);
        if (users.size() != userIds.size()) {
            throw new BizException(ErrorCode.NOT_FOUND, "部分成员不存在");
        }
        boolean hasDisabled = users.stream().anyMatch(user ->
                Integer.valueOf(DELETED).equals(user.getIsDeleted())
                        || Integer.valueOf(STATUS_DISABLED).equals(user.getStatus()));
        if (hasDisabled) {
            throw new BizException(ErrorCode.FORBIDDEN, "部分成员不存在或已被禁用");
        }
    }

    private String normalizeName(String name, boolean required) {
        if (!StringUtils.hasText(name)) {
            if (required) {
                throw new BizException(ErrorCode.PARAM_INVALID, "群名称不能为空");
            }
            return "";
        }
        String trimmed = name.trim();
        if (trimmed.length() > MAX_NAME_LENGTH) {
            throw new BizException(ErrorCode.PARAM_INVALID, "群名称不能超过 64 个字符");
        }
        return trimmed;
    }

    private void addMemberRow(Long groupId, Long userId, int role, LocalDateTime now) {
        GroupMember member = new GroupMember();
        member.setGroupId(groupId);
        member.setUserId(userId);
        member.setRole(role);
        member.setCreateTime(now);
        member.setUpdateTime(now);
        groupMemberMapper.insert(member);
    }

    private void appendGroupSystemMessage(Long groupId, String text) {
        Conversation conversation = conversationService.getGroupConversation(groupId);
        if (conversation != null) {
            messageService.appendSystem(conversation.getId(), text);
        }
    }

    private void publishGroupChanged(Set<Long> userIds, Long groupId, String action) {
        if (!userIds.isEmpty()) {
            eventPublisher.publishGroupChanged(userIds, groupId, action);
        }
    }

    private void publishGroupChanged(List<Long> userIds, Long groupId, String action) {
        if (!userIds.isEmpty()) {
            eventPublisher.publishGroupChanged(userIds, groupId, action);
        }
    }

    private GroupMemberVO toVO(GroupMember member, User user) {
        if (user == null) {
            return null;
        }
        GroupMemberVO vo = new GroupMemberVO();
        vo.setUserId(user.getId());
        vo.setNickname(user.getNickname());
        vo.setAvatarUrl(user.getAvatarUrl());
        vo.setRole(member.getRole());
        return vo;
    }
}
