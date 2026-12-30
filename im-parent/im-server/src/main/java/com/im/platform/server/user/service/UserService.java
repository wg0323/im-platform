package com.im.platform.server.user.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.im.platform.server.user.entity.User;
import com.im.platform.server.user.vo.UserVO;

import java.util.List;

/**
 * 用户服务。
 */
public interface UserService extends IService<User> {

    /**
     * 按业务用户标识查询用户（含已逻辑删除）。
     *
     * @param externalUserId 业务用户标识
     * @return 用户，不存在返回 null
     */
    User getByExternalUserId(String externalUserId);

    /**
     * 校验用户存在且未逻辑删除。
     *
     * @param userId 用户 ID
     * @return 用户
     */
    User requireUser(Long userId);

    /**
     * 查询当前登录用户资料。
     *
     * @param userId 用户 ID
     * @return 用户资料
     */
    UserVO getMe(Long userId);

    /**
     * 按业务标识新增或更新用户资料；已逻辑删除用户会被恢复。
     *
     * @param externalUserId 业务用户标识
     * @param nickname       昵称
     * @param avatarUrl      头像 URL
     * @return 用户资料
     */
    UserVO upsertByExternalUserId(String externalUserId, String nickname, String avatarUrl);

    /**
     * 设置用户启用状态。
     *
     * @param userId 用户 ID
     * @param status 0-正常，1-禁用
     */
    void updateStatus(Long userId, Integer status);

    /**
     * 逻辑删除用户。
     *
     * @param userId 用户 ID
     */
    void markDeleted(Long userId);

    /**
     * 按昵称前缀或完整业务标识精确匹配搜索用户。
     *
     * @param currentUserId 当前用户 ID
     * @param keyword       关键字
     * @return 最多 20 条结果
     */
    List<UserVO> search(Long currentUserId, String keyword);
}
