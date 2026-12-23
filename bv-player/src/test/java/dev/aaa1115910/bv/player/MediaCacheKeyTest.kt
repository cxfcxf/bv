package dev.aaa1115910.bv.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class MediaCacheKeyTest {
    private val path = "upgcxcode/12/34/123456789/123456789-1-30080.m4s"

    @Test
    fun `same file on another cdn or with another signature shares the key`() {
        assertEquals(
            mediaCacheKey("https://a.bilivideo.com/$path?deadline=1&upsig=x"),
            mediaCacheKey("https://b.akamaized.net/$path?deadline=2&upsig=y")
        )
    }

    @Test
    fun `different renditions do not share the key`() {
        assertNotEquals(
            mediaCacheKey("https://a/$path"),
            mediaCacheKey("https://a/${path.replace("30080", "30064")}")
        )
    }

    @Test
    fun `unknown file names keep their full address`() {
        assertEquals("https://a/live/index.mp4", mediaCacheKey("https://a/live/index.mp4?t=1"))
        assertNotEquals(mediaCacheKey("https://a/x/1.m4s"), mediaCacheKey("https://b/x/1.m4s"))
    }
}
