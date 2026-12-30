package com.im.platform.server.internal.service.impl;

import com.im.platform.common.exception.BizException;
import com.im.platform.common.exception.ErrorCode;
import com.im.platform.framework.token.TokenPair;
import com.im.platform.framework.token.TokenService;
import com.im.platform.server.internal.dto.AuthTokenRequest;
import com.im.platform.server.internal.dto.RevokeRequest;
import com.im.platform.server.internal.service.InternalAuthService;
import com.im.platform.server.internal.vo.InternalTokenVO;
import com.im.platform.server.user.entity.User;
import com.im.platform.server.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 业务侧换票与撤销实现。
 */
@Service
@RequiredArgsConstructor
public class InternalAuthServiceImpl implements InternalAuthService {

    private static final int STATUS_DISABLED = 1;
    private static final int DELETED = 1;

    private final UserService userService;
    private final TokenService tokenService;

    @Override
    public InternalTokenVO issueToken(AuthTokenRequest request) {
        User user = userService.getByExternalUserId(request.getExternalUserId());
        if (user == null || Integer.valueOf(DELETED).equals(user.getIsDeleted())) {
            throw new BizException(ErrorCode.NOT_FOUND, "用户不存在");
        }
        if (Integer.valueOf(STATUS_DISABLED).equals(user.getStatus())) {
            throw new BizException(ErrorCode.FORBIDDEN, "用户已被禁用");
        }
        TokenPair pair = tokenService.issueForDevice(user.getId(),
                request.getClientType().trim(), request.getDeviceId().trim());
        return new InternalTokenVO(user.getId(), pair.accessToken(), pair.accessExpiresIn(),
                pair.refreshToken(), pair.refreshExpiresIn());
    }

    @Override
    public void revoke(RevokeRequest request) {
        boolean hasUser = StringUtils.hasText(request.getExternalUserId());
        boolean hasDevice = StringUtils.hasText(request.getDeviceId());
        if (!hasUser && !hasDevice) {
            throw new BizException(ErrorCode.PARAM_INVALID, "externalUserId 与 deviceId 至少传一个");
        }
        if (hasUser) {
            User user = userService.getByExternalUserId(request.getExternalUserId());
            if (user == null) {
                return;
            }
            if (hasDevice) {
                tokenService.revokeByDeviceId(request.getDeviceId().trim());
            } else {
                tokenService.revokeAll(user.getId());
            }
            return;
        }
        tokenService.revokeByDeviceId(request.getDeviceId().trim());
    }
}
