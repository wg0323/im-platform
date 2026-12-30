package com.im.platform.sdk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ReconnectPolicyTest {

    @Test
    fun should_returnBaseDelay_when_firstAttempt() {
        val policy = ReconnectPolicy(random = Random(1))
        assertEquals(ReconnectPolicy.BASE_DELAY_MS, policy.delayMillis(0))
    }

    @Test
    fun should_stayWithinJitterRange_when_attemptIncreases() {
        val policy = ReconnectPolicy(random = Random(7))
        val expectedCeilings = listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L)
        expectedCeilings.forEachIndexed { attempt, ceiling ->
            repeat(50) {
                val delay = policy.delayMillis(attempt)
                assertTrue(
                    "attempt=$attempt delay=$delay ceiling=$ceiling",
                    delay in ReconnectPolicy.BASE_DELAY_MS..ceiling,
                )
            }
        }
    }

    @Test
    fun should_neverExceedMaxDelay_when_attemptVeryLarge() {
        val policy = ReconnectPolicy(random = Random(42))
        repeat(200) {
            val delay = policy.delayMillis(100)
            assertTrue(delay in ReconnectPolicy.BASE_DELAY_MS..ReconnectPolicy.MAX_DELAY_MS)
        }
    }
}
