package com.im.platform.demo

import android.content.SharedPreferences
import java.util.UUID

/**
 * demo 连接配置：开发服务器地址、Internal 端口与 dev 换票参数（仅用于联调演示）。
 */
class DemoConfigStore(private val preferences: SharedPreferences) {

    var serverHost: String
        get() = preferences.getString(KEY_HOST, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.SERVER_HOST
        set(value) {
            preferences.edit().putString(KEY_HOST, value).apply()
        }

    var internalPort: String
        get() = preferences.getString(KEY_PORT, null)?.takeIf { it.isNotBlank() } ?: BuildConfig.INTERNAL_PORT
        set(value) {
            preferences.edit().putString(KEY_PORT, value).apply()
        }

    var internalToken: String
        get() = preferences.getString(KEY_INTERNAL_TOKEN, "").orEmpty()
        set(value) {
            preferences.edit().putString(KEY_INTERNAL_TOKEN, value).apply()
        }

    var externalUserId: String
        get() = preferences.getString(KEY_EXTERNAL_USER, "").orEmpty()
        set(value) {
            preferences.edit().putString(KEY_EXTERNAL_USER, value).apply()
        }

    var nickname: String
        get() = preferences.getString(KEY_NICKNAME, "").orEmpty()
        set(value) {
            preferences.edit().putString(KEY_NICKNAME, value).apply()
        }

    fun deviceId(): String {
        val stored = preferences.getString(KEY_DEVICE_ID, null)
        if (!stored.isNullOrBlank()) {
            return stored
        }
        val generated = UUID.randomUUID().toString()
        preferences.edit().putString(KEY_DEVICE_ID, generated).apply()
        return generated
    }

    companion object {
        private const val KEY_HOST = "server_host"
        private const val KEY_PORT = "internal_port"
        private const val KEY_INTERNAL_TOKEN = "internal_token"
        private const val KEY_EXTERNAL_USER = "external_user_id"
        private const val KEY_NICKNAME = "nickname"
        private const val KEY_DEVICE_ID = "device_id"
    }
}
