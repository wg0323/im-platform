package com.im.platform.server.group.service;

import com.im.platform.common.response.CursorPage;
import com.im.platform.server.group.dto.CreateGroupRequest;
import com.im.platform.server.group.vo.GroupExportVO;
import com.im.platform.server.group.vo.GroupMemberExportVO;
import com.im.platform.server.group.dto.UpdateGroupRequest;
import com.im.platform.server.group.vo.GroupVO;

import java.util.List;

/**
 * 群服务。
 */
public interface GroupService {

    GroupVO create(Long ownerId, CreateGroupRequest request);

    /**
     * 按业务侧给定成员直接建群（不做成员列表非空校验）。
     *
     * @param ownerId  群主用户 ID
     * @param name     群名称
     * @param memberIds 初始成员 ID 列表（不含群主）
     * @return 群信息
     */
    GroupVO createForOwner(Long ownerId, String name, List<Long> memberIds);

    GroupVO detail(Long userId, Long groupId);

    /**
     * 修改群资料，仅群主可操作。
     *
     * @param ownerId 群主用户 ID
     * @param groupId 群 ID
     * @param request 修改内容
     * @return 群信息
     */
    GroupVO updateProfile(Long ownerId, Long groupId, UpdateGroupRequest request);

    /**
     * 成员拉人，仅群成员可操作。
     *
     * @param operatorId 操作者用户 ID
     * @param groupId    群 ID
     * @param userIds    待加入用户 ID 列表
     */
    void addMembers(Long operatorId, Long groupId, List<Long> userIds);

    /**
     * 业务侧批量加人（不做操作者成员校验）。
     *
     * @param groupId 群 ID
     * @param userIds 待加入用户 ID 列表
     */
    void addMembersInternal(Long groupId, List<Long> userIds);

    /**
     * 群主踢人或本人退群；群主不能直接退群。
     *
     * @param operatorId 操作者用户 ID
     * @param groupId    群 ID
     * @param targetUserId 目标用户 ID
     */
    void removeMember(Long operatorId, Long groupId, Long targetUserId);

    /**
     * 业务侧移除成员（不做操作者校验）。
     *
     * @param groupId 群 ID
     * @param userId  用户 ID
     */
    void removeMemberInternal(Long groupId, Long userId);

    /**
     * 转让群主，仅群主可操作。
     *
     * @param ownerId     当前群主用户 ID
     * @param groupId     群 ID
     * @param newOwnerId  新群主用户 ID
     */
    void transferOwner(Long ownerId, Long groupId, Long newOwnerId);

    /**
     * 解散群，仅群主可操作。
     *
     * @param ownerId 群主用户 ID
     * @param groupId 群 ID
     */
    void dissolve(Long ownerId, Long groupId);

    /**
     * 处理用户删除时涉及的群：解散其持有的群（或转交给指定成员）并退出其他群。
     *
     * @param userId         待删除用户 ID
     * @param transferOwnerToUserId 转交对象用户 ID，为空表示解散
     */
    void handleUserDeletion(Long userId, Long transferOwnerToUserId);

    /**
     * 游标导出群信息（含已解散）。
     *
     * @param cursor 游标
     * @param limit  每页条数
     * @return 分页结果
     */
    CursorPage<GroupExportVO> exportGroups(Long cursor, int limit);

    /**
     * 游标导出群成员。
     *
     * @param groupId 群 ID
     * @param cursor  游标
     * @param limit   每页条数
     * @return 分页结果
     */
    CursorPage<GroupMemberExportVO> exportGroupMembers(Long groupId, Long cursor, int limit);

    /**
     * 业务侧解散群（不做操作者校验）。
     *
     * @param groupId 群 ID
     */
    void dissolveInternal(Long groupId);
}
