package com.im.platform.sdk

/**
 * SDK 接入配置。
 *
 * @param baseUrl REST 根地址，需以 / 结尾，例如 http://192.168.1.10:8080/
 * @param wsUrl   WebSocket 地址，例如 ws://192.168.1.10:8081/ws
 * @param enableHttpLogging 是否开启 OkHttp 日志（仅调试包使用）
 */
data class ImSdkConfig(
    val baseUrl: String,
    val wsUrl: String,
    val enableHttpLogging: Boolean = false,
) {
    init {
        require(baseUrl.startsWith("http://") || baseUrl.startsWith("https://")) {
            "baseUrl 必须为 http:// 或 https:// 开头"
        }
        require(baseUrl.endsWith("/")) { "baseUrl 必须以 / 结尾" }
        require(wsUrl.startsWith("ws://") || wsUrl.startsWith("wss://")) {
            "wsUrl 必须为 ws:// 或 wss:// 开头"
        }
    }
}
