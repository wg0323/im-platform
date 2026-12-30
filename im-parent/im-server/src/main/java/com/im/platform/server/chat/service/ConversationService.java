package com.im.platform.server.chat.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.im.platform.server.chat.entity.Conversation;
import com.im.platform.server.chat.entity.ConversationMember;
import com.im.platform.server.chat.vo.ConversationVO;

import java.util.Collection;
import java.util.List;

/**
 * 会话服务。
 */
public interface ConversationService extends IService<Conversation> {

    Conversation getOrCreateSingle(Long userId, Long peerUserId);

    Conversation createGroupConversation(Long groupId, List<Long> userIds);

    /**
     * 查询群会话。
     *
     * @param groupId 群 ID
     * @return 会话，不存在返回 null
     */
    Conversation getGroupConversation(Long groupId);

    /**
     * 向会话追加成员，入会话时的未读起点取当前会话最新序号。
     *
     * @param conversationId 会话 ID
     * @param userIds        用户 ID 集合
     */
    void addMembers(Long conversationId, Collection<Long> userIds);

    /**
     * 从会话移除成员。
     *
     * @param conversationId 会话 ID
     * @param userId         用户 ID
     */
    void removeMember(Long conversationId, Long userId);

    Conversation requireMember(Long userId, Long conversationId);

    ConversationMember getMember(Long conversationId, Long userId);

    ConversationVO getSingleVO(Long userId, Long peerUserId);

    List<ConversationVO> listConversations(Long userId);

    void markRead(Long userId, Long conversationId, Long seq);

    /**
     * 移除某用户的全部会话成员关系并通知订阅移除。
     *
     * @param userId 用户 ID
     */
    void removeAllMemberships(Long userId);
}
