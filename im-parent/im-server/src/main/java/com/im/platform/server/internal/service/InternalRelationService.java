package com.im.platform.server.internal.service;

import com.im.platform.common.response.CursorPage;
import com.im.platform.server.friend.vo.FriendExportVO;
import com.im.platform.server.group.vo.GroupExportVO;
import com.im.platform.server.group.vo.GroupMemberExportVO;
import com.im.platform.server.internal.dto.FriendRelationRequest;
import com.im.platform.server.internal.dto.InternalCreateGroupRequest;

import java.util.List;

/**
 * 业务侧好友与群组管理。
 */
public interface InternalRelationService {

    List<String> listFriends(String externalUserId);

    void putFriends(FriendRelationRequest request);

    void deleteFriends(String from, String to);

    Long createGroup(InternalCreateGroupRequest request);

    void addMembers(Long groupId, List<String> externalUserIds);

    void removeMembers(Long groupId, List<String> externalUserIds);

    void dissolveGroup(Long groupId);

    CursorPage<GroupExportVO> exportGroups(Long cursor, int limit);

    CursorPage<GroupMemberExportVO> exportGroupMembers(Long groupId, Long cursor, int limit);

    CursorPage<FriendExportVO> exportFriends(Long cursor, int limit);
}
