package com.im.platform.server.ws.service;

import com.im.platform.server.chat.vo.MessageVO;
import com.im.platform.server.friend.vo.FriendRequestVO;

import java.util.Collection;

/**
 * 投递事件发布：事务提交后写入 Redis Stream，供各网关实例消费。
 */
public interface WsEventPublisher {

    /**
     * 发布新消息事件。
     *
     * @param message 已落库的消息
     */
    void publishMessageNew(MessageVO message);

    /**
     * 发布会话订阅变化事件。
     *
     * @param conversationId 会话 ID
     * @param action         created / removed
     * @param userIds        受影响的用户
     */
    void publishConversationChanged(Long conversationId, String action, Collection<Long> userIds);

    /**
     * 发布定向好友申请事件。
     *
     * @param toUserId 接收方用户 ID
     * @param request  好友申请
     */
    void publishFriendRequest(Long toUserId, FriendRequestVO request);

    /**
     * 发布好友关系变化事件。
     *
     * @param userIds       受影响的用户
     * @param friendUserId  关系变更的对端用户
     * @param action        created / removed
     */
    void publishFriendChanged(Collection<Long> userIds, Long friendUserId, String action);

    /**
     * 发布群变化事件。
     *
     * @param userIds 受影响的用户
     * @param groupId 群 ID
     * @param action  created / updated / joined / left / dissolved / transferred
     */
    void publishGroupChanged(Collection<Long> userIds, Long groupId, String action);

    /**
     * 发布会话撤销事件，各网关收到后断开该用户的连接。
     *
     * @param userId 目标用户 ID
     */
    void publishSessionRevoked(Long userId);
}
