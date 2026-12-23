package dev.aaa1115910.bv.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SeekStepTest {
    @Test
    fun `tap moves a fixed step`() {
        assertEquals(10_000L, seekStepMs(0, 600_000L))
        assertEquals(10_000L, seekStepMs(0, 7_200_000L))
        assertEquals(5_000L, seekStepMs(0, 60_000L))
    }

    @Test
    fun `holding accelerates`() {
        val duration = 1_800_000L
        assertTrue(seekStepMs(30, duration) > seekStepMs(5, duration))
        assertTrue(seekStepMs(80, duration) > seekStepMs(30, duration))
    }

    @Test
    fun `any length can be crossed in a few seconds of holding`() {
        listOf(300_000L, 1_800_000L, 7_200_000L).forEach { duration ->
            var position = 0L
            var repeats = 0
            while (position < duration) position += seekStepMs(repeats++, duration)
            // 按住时约每 50ms 重复一次
            assertTrue(repeats * 50 in 3_000..12_000, "duration=$duration repeats=$repeats")
        }
    }
}
