package com.im.platform.sdk

/**
 * 令牌存储抽象：生产由 ImTokenStore 持久化，测试使用内存实现。
 */
interface TokenStorage {

    /** 当前令牌快照；未登录为 null。 */
    val current: ImTokens?

    /** 保存令牌（刷新成功或业务后端换票后调用）。 */
    suspend fun save(tokens: ImTokens)

    /** 清空令牌。 */
    suspend fun clear()
}
