package dev.aaa1115910.bv.util

import dev.aaa1115910.bv.player.CdnScores
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CdnOrderTest {
    private val akamai = "https://upos-hz-mirrorakam.akamaized.net/a.m4s?x=1"
    private val cos = "https://upos-sz-mirrorcosov.bilivideo.com/a.m4s?x=2"
    private val pcdn = "https://xy1x2x3x4xy.mcdn.bilivideo.cn:4483/a.m4s"
    private val ip = "https://203.0.113.7:8080/a.m4s"

    private var now = 0L
    private val scores = CdnScores { now }

    private fun order(keyword: String? = null, official: Boolean = false) =
        orderCdnUrls(listOf(pcdn, cos, akamai), keyword, official, scores)

    @Test
    fun `keeps api order when nothing is known`() {
        assertEquals(listOf(pcdn, cos, akamai), order())
    }

    @Test
    fun `measured faster mirrors come first`() {
        scores.record(CdnScores.hostOf(cos), 600)
        scores.record(CdnScores.hostOf(akamai), 90)
        assertEquals(listOf(akamai, cos, pcdn), order())
    }

    @Test
    fun `user choice beats measured speed and nothing is dropped`() {
        scores.record(CdnScores.hostOf(cos), 10)
        assertEquals(listOf(akamai, cos, pcdn), order(keyword = "mirrorakam"))
    }

    @Test
    fun `official preference pushes pcdn to the back`() {
        scores.record(CdnScores.hostOf(pcdn), 1)
        assertEquals(listOf(cos, akamai, pcdn), order(official = true))
    }

    @Test
    fun `failed mirror goes last until it expires`() {
        scores.markFailed(CdnScores.hostOf(pcdn))
        assertEquals(listOf(cos, akamai, pcdn), order())
        now += 3 * 60_000L
        assertEquals(listOf(pcdn, cos, akamai), order())
    }

    @Test
    fun `recognises official hosts`() {
        assertTrue(isOfficialCdn(akamai))
        assertTrue(isOfficialCdn(cos))
        assertFalse(isOfficialCdn(pcdn))
        assertFalse(isOfficialCdn(ip))
    }
}
