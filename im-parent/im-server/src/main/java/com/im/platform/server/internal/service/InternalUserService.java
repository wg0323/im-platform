package com.im.platform.server.internal.service;

import com.im.platform.server.internal.dto.UserUpsertRequest;
import com.im.platform.server.internal.vo.InternalUserVO;

import java.util.List;

/**
 * 业务侧用户同步与回收。
 */
public interface InternalUserService {

    InternalUserVO upsert(UserUpsertRequest request);

    List<InternalUserVO> batchUpsert(List<UserUpsertRequest> requests);

    void updateStatus(String externalUserId, Integer status);

    void deleteUser(String externalUserId, boolean purge, String transferOwnerToExternalId);
}
