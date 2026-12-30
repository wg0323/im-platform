package com.im.platform.sdk

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.imTokenDataStore: DataStore<Preferences> by preferencesDataStore(name = "im_sdk_tokens")

private val KEY_ACCESS_TOKEN = stringPreferencesKey("access_token")
private val KEY_REFRESH_TOKEN = stringPreferencesKey("refresh_token")
private val KEY_ACCESS_EXPIRES_AT = longPreferencesKey("access_expires_at")
private val KEY_IM_USER_ID = stringPreferencesKey("im_user_id")

/**
 * 当前设备令牌状态。
 *
 * @param accessToken     访问令牌
 * @param refreshToken    刷新令牌
 * @param accessExpiresAt 访问令牌过期时间戳（毫秒）
 * @param imUserId        IM 用户 ID
 */
data class ImTokens(
    val accessToken: String,
    val refreshToken: String,
    val accessExpiresAt: Long,
    val imUserId: String? = null,
)

/**
 * 令牌持久化：由业务后端换票后写入，SDK 内部刷新后回写，登出或凭证失效时清空。
 */
class ImTokenStore(context: Context) : TokenStorage {

    private val appContext = context.applicationContext

    @Volatile
    override var current: ImTokens? = null
        private set

    val tokens: Flow<ImTokens?> = appContext.imTokenDataStore.data.map { preferences ->
        val accessToken = preferences[KEY_ACCESS_TOKEN] ?: return@map null
        val refreshToken = preferences[KEY_REFRESH_TOKEN] ?: return@map null
        ImTokens(
            accessToken = accessToken,
            refreshToken = refreshToken,
            accessExpiresAt = preferences[KEY_ACCESS_EXPIRES_AT] ?: 0L,
            imUserId = preferences[KEY_IM_USER_ID],
        ).also { current = it }
    }

    override suspend fun save(tokens: ImTokens) {
        current = tokens
        appContext.imTokenDataStore.edit { preferences ->
            preferences[KEY_ACCESS_TOKEN] = tokens.accessToken
            preferences[KEY_REFRESH_TOKEN] = tokens.refreshToken
            preferences[KEY_ACCESS_EXPIRES_AT] = tokens.accessExpiresAt
            tokens.imUserId?.let { preferences[KEY_IM_USER_ID] = it } ?: preferences.remove(KEY_IM_USER_ID)
        }
    }

    override suspend fun clear() {
        current = null
        appContext.imTokenDataStore.edit { preferences ->
            preferences.remove(KEY_ACCESS_TOKEN)
            preferences.remove(KEY_REFRESH_TOKEN)
            preferences.remove(KEY_ACCESS_EXPIRES_AT)
            preferences.remove(KEY_IM_USER_ID)
        }
    }

    suspend fun load(): ImTokens? {
        val preferences = appContext.imTokenDataStore.data.first()
        val accessToken = preferences[KEY_ACCESS_TOKEN] ?: return null
        val refreshToken = preferences[KEY_REFRESH_TOKEN] ?: return null
        return ImTokens(
            accessToken = accessToken,
            refreshToken = refreshToken,
            accessExpiresAt = preferences[KEY_ACCESS_EXPIRES_AT] ?: 0L,
            imUserId = preferences[KEY_IM_USER_ID],
        ).also { current = it }
    }
}
