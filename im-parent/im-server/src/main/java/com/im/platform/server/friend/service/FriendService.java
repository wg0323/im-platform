package com.im.platform.server.friend.service;

import com.im.platform.server.friend.dto.SendFriendRequestRequest;
import com.im.platform.server.friend.vo.FriendRequestVO;
import com.im.platform.common.response.CursorPage;
import com.im.platform.server.friend.vo.FriendExportVO;
import com.im.platform.server.friend.vo.FriendVO;

import java.util.List;

/**
 * 好友服务。
 */
public interface FriendService {

    void sendRequest(Long fromUserId, SendFriendRequestRequest request);

    List<FriendRequestVO> listRequests(Long userId, String type);

    void accept(Long userId, Long requestId);

    void reject(Long userId, Long requestId);

    List<FriendVO> listFriends(Long userId);

    List<Long> listFriendIds(Long userId);

    boolean areFriends(Long userId, Long otherUserId);

    /**
     * 业务侧建立双向好友关系，幂等。
     *
     * @param userId   用户 A
     * @param friendId 用户 B
     */
    boolean addFriends(Long userId, Long friendId);

    /**
     * 游标导出单向好友关系边。
     *
     * @param cursor 游标（上一页最后一条 id），空表示从头
     * @param limit  每页条数
     * @return 分页结果
     */
    CursorPage<FriendExportVO> exportFriends(Long cursor, int limit);

    /**
     * 解除好友关系，幂等。
     *
     * @param userId   当前用户
     * @param friendId 对方用户
     */
    boolean removeFriend(Long userId, Long friendId);
}
