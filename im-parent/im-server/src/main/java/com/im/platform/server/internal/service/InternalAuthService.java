package com.im.platform.server.internal.service;

import com.im.platform.server.internal.dto.AuthTokenRequest;
import com.im.platform.server.internal.dto.RevokeRequest;
import com.im.platform.server.internal.vo.InternalTokenVO;

/**
 * 业务侧换票与撤销。
 */
public interface InternalAuthService {

    InternalTokenVO issueToken(AuthTokenRequest request);

    void revoke(RevokeRequest request);
}
