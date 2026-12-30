package com.im.platform.client;

import java.util.List;

/**
 * im-client-java 使用的简单数据模型。
 */
public final class ImModels {

    private ImModels() {
    }

    /** 用户同步入参。 */
    public record UserUpsert(String externalUserId, String nickname, String avatarUrl) {
    }

    /** 换票结果。 */
    public record ImToken(Long imUserId, String accessToken, Long accessTokenExpiresIn,
                          String refreshToken, Long refreshTokenExpiresIn) {
    }

    /** 分组导出项。 */
    public record GroupItem(Long id, String name, String ownerExternalUserId,
                            Integer memberCount, Integer isDeleted) {
    }

    /** 群成员导出项。 */
    public record GroupMemberItem(Long id, Long groupId, String externalUserId, Integer role) {
    }

    /** 好友关系导出项。 */
    public record FriendEdgeItem(Long id, String fromExternalUserId, String toExternalUserId) {
    }

    /** 批量同步结果项。 */
    public record ImUserId(Long imUserId) {
    }

    /** 建群结果。 */
    public record GroupId(Long groupId) {
    }

    /** 好友列表。 */
    public record FriendList(List<String> externalUserIds) {
    }
}
