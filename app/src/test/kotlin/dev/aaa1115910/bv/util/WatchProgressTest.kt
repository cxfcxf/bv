package dev.aaa1115910.bv.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WatchProgressTest {
    @Test
    fun `finished video fills the bar`() = assertEquals(1f, watchedFraction(-1, 200))

    @Test
    fun `partly watched video is proportional`() = assertEquals(0.25f, watchedFraction(50, 200))

    @Test
    fun `progress past the end is capped`() = assertEquals(1f, watchedFraction(210, 200))

    @Test
    fun `unwatched or unknown duration shows no bar`() {
        assertNull(watchedFraction(0, 200))
        assertNull(watchedFraction(50, 0))
    }
}
