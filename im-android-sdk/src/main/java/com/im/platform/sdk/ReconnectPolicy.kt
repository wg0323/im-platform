package com.im.platform.sdk

import kotlin.math.min
import kotlin.random.Random

/**
 * 断线重连退避策略：第 n 次尝试在 [1 秒, min(30 秒, 1 秒 << n)] 区间内随机取值，
 * 避免大量客户端在同一时刻重连（重连风暴）。
 */
class ReconnectPolicy(
    private val baseDelayMs: Long = BASE_DELAY_MS,
    private val maxDelayMs: Long = MAX_DELAY_MS,
    private val random: Random = Random.Default,
) {

    /**
     * 计算本次重连前应等待的毫秒数。
     *
     * @param attempt 从 0 开始的连续重试次数
     * @return [baseDelayMs, maxDelayMs] 内的随机延迟
     */
    fun delayMillis(attempt: Int): Long {
        val exponent = attempt.coerceAtLeast(0).coerceAtMost(MAX_SHIFT)
        val ceiling = min(maxDelayMs, baseDelayMs shl exponent)
        if (ceiling <= baseDelayMs) {
            return baseDelayMs
        }
        return random.nextLong(baseDelayMs, ceiling + 1)
    }

    companion object {
        const val BASE_DELAY_MS = 1_000L
        const val MAX_DELAY_MS = 30_000L
        private const val MAX_SHIFT = 5
    }
}
