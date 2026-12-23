package dev.aaa1115910.bv.viewmodel.player

import dev.aaa1115910.bv.viewmodel.player.VideoPlayerV3ViewModel.Companion.resumePositionMs
import kotlin.test.Test
import kotlin.test.assertEquals

class ResumePositionTest {
    @Test
    fun `resumes in the middle and restarts when nearly finished`() {
        assertEquals(60_000L, resumePositionMs(60_000L, 600_000L))
        assertEquals(0L, resumePositionMs(598_000L, 600_000L))
        assertEquals(0L, resumePositionMs(-1L, 600_000L))
        assertEquals(60_000L, resumePositionMs(60_000L, 0L))
    }
}
