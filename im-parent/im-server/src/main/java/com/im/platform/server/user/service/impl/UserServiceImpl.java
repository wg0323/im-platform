package com.im.platform.server.user.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.im.platform.common.exception.BizException;
import com.im.platform.common.exception.ErrorCode;
import com.im.platform.common.util.BeanUtils;
import com.im.platform.server.user.entity.User;
import com.im.platform.server.user.mapper.UserMapper;
import com.im.platform.server.user.service.UserService;
import com.im.platform.server.user.vo.UserVO;
import com.im.platform.server.webhook.service.WebhookOutboxService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 用户服务实现。
 */
@Service
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private static final int STATUS_NORMAL = 0;
    private static final int STATUS_DISABLED = 1;
    private static final int NOT_DELETED = 0;
    private static final int DELETED = 1;
    private static final int MAX_NICKNAME_LENGTH = 32;
    private static final int MAX_EXTERNAL_ID_LENGTH = 64;
    private static final int MAX_AVATAR_URL_LENGTH = 512;
    private static final int SEARCH_LIMIT = 20;

    private final WebhookOutboxService webhookOutboxService;

    @Override
    public User getByExternalUserId(String externalUserId) {
        if (!StringUtils.hasText(externalUserId)) {
            return null;
        }
        return lambdaQuery().eq(User::getExternalUserId, externalUserId.trim()).one();
    }

    @Override
    public User requireUser(Long userId) {
        User user = userId == null ? null : getById(userId);
        if (user == null || Integer.valueOf(DELETED).equals(user.getIsDeleted())) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        return user;
    }

    @Override
    public UserVO getMe(Long userId) {
        return toVO(requireUser(userId));
    }

    @Override
    public UserVO upsertByExternalUserId(String externalUserId, String nickname, String avatarUrl) {
        String normalizedExternalId = normalizeExternalUserId(externalUserId);
        String normalizedNickname = normalizeNickname(nickname);
        String normalizedAvatarUrl = normalizeAvatarUrl(avatarUrl);
        LocalDateTime now = LocalDateTime.now();
        User existing = lambdaQuery().eq(User::getExternalUserId, normalizedExternalId).one();
        if (existing != null) {
            boolean restored = Integer.valueOf(DELETED).equals(existing.getIsDeleted());
            existing.setNickname(normalizedNickname);
            existing.setAvatarUrl(normalizedAvatarUrl);
            if (restored) {
                existing.setIsDeleted(NOT_DELETED);
                existing.setStatus(STATUS_NORMAL);
            }
            existing.setUpdateTime(now);
            updateById(existing);
            if (restored) {
                publishUserCreated(existing);
            }
            return toVO(existing);
        }
        User user = new User();
        user.setExternalUserId(normalizedExternalId);
        user.setNickname(normalizedNickname);
        user.setAvatarUrl(normalizedAvatarUrl);
        user.setSignature("");
        user.setStatus(STATUS_NORMAL);
        user.setIsDeleted(NOT_DELETED);
        user.setCreateTime(now);
        user.setUpdateTime(now);
        save(user);
        publishUserCreated(user);
        return toVO(user);
    }

    @Override
    public void updateStatus(Long userId, Integer status) {
        if (status == null || (status != STATUS_NORMAL && status != STATUS_DISABLED)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "状态仅支持 0 或 1");
        }
        User user = requireUser(userId);
        user.setStatus(status);
        user.setUpdateTime(LocalDateTime.now());
        updateById(user);
    }

    @Override
    public void markDeleted(Long userId) {
        User user = getById(userId);
        if (user == null) {
            return;
        }
        user.setIsDeleted(DELETED);
        user.setUpdateTime(LocalDateTime.now());
        updateById(user);
        Map<String, Object> data = new HashMap<>();
        data.put("imUserId", user.getId());
        data.put("externalUserId", user.getExternalUserId());
        webhookOutboxService.enqueue("user.deleted", data);
    }

    private void publishUserCreated(User user) {
        Map<String, Object> data = new HashMap<>();
        data.put("imUserId", user.getId());
        data.put("externalUserId", user.getExternalUserId());
        data.put("nickname", user.getNickname());
        data.put("avatarUrl", user.getAvatarUrl());
        webhookOutboxService.enqueue("user.created", data);
    }

    @Override
    public List<UserVO> search(Long currentUserId, String keyword) {
        String normalized = normalizeKeyword(keyword);
        if (!StringUtils.hasText(normalized)) {
            return List.of();
        }
        return lambdaQuery()
                .ne(User::getId, currentUserId)
                .eq(User::getStatus, STATUS_NORMAL)
                .eq(User::getIsDeleted, NOT_DELETED)
                .and(wrapper -> wrapper
                        .likeRight(User::getNickname, normalized)
                        .or()
                        .eq(User::getExternalUserId, normalized))
                .orderByAsc(User::getId)
                .last("LIMIT " + SEARCH_LIMIT)
                .list()
                .stream()
                .map(this::toVO)
                .toList();
    }

    private static String normalizeExternalUserId(String externalUserId) {
        if (!StringUtils.hasText(externalUserId)) {
            throw new BizException(ErrorCode.PARAM_INVALID, "externalUserId 不能为空");
        }
        String trimmed = externalUserId.trim();
        if (trimmed.length() > MAX_EXTERNAL_ID_LENGTH) {
            throw new BizException(ErrorCode.PARAM_INVALID, "externalUserId 长度不能超过 64");
        }
        return trimmed;
    }

    private static String normalizeNickname(String nickname) {
        String value = nickname == null ? "" : nickname.trim();
        if (value.length() > MAX_NICKNAME_LENGTH) {
            throw new BizException(ErrorCode.PARAM_INVALID, "昵称长度不能超过 32");
        }
        return value;
    }

    private static String normalizeAvatarUrl(String avatarUrl) {
        if (avatarUrl == null) {
            return null;
        }
        String trimmed = avatarUrl.trim();
        if (trimmed.length() > MAX_AVATAR_URL_LENGTH) {
            throw new BizException(ErrorCode.PARAM_INVALID, "avatarUrl 长度不能超过 512");
        }
        return trimmed;
    }

    private static String normalizeKeyword(String keyword) {
        return keyword == null ? "" : keyword.trim().replace("%", "").replace("_", "");
    }

    private UserVO toVO(User user) {
        return BeanUtils.toBean(user, UserVO.class);
    }
}
