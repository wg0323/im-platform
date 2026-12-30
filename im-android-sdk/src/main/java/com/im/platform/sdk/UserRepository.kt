package com.im.platform.sdk

import com.im.platform.sdk.internal.HttpSupport
import com.im.platform.sdk.model.UserDto
import com.im.platform.sdk.model.requireData

/**
 * 用户资料数据访问。
 */
class UserRepository(private val api: ApiService) {

    suspend fun me(): UserDto = HttpSupport.call { api.me().requireData() }

    suspend fun searchUsers(keyword: String): List<UserDto> =
        HttpSupport.call { api.searchUsers(keyword).requireData() }
}
