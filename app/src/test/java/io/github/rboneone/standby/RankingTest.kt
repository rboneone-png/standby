package io.github.rboneone.standby

import org.junit.Assert.assertEquals
import org.junit.Test

class RankingTest {
    private fun on(t: Long, pkg: String = "a", cls: String = "s") = ServiceEvent(t, pkg, cls, true)
    private fun off(t: Long, pkg: String = "a", cls: String = "s") = ServiceEvent(t, pkg, cls, false)

    @Test fun clipsToWindow() {
        assertEquals(mapOf("a" to 100L), serviceDurations(listOf(on(50), off(500)), 100, 200))
        assertEquals(emptyMap<String, Long>(), serviceDurations(listOf(on(10), off(20)), 100, 200))
    }

    @Test fun handlesMissingStartOrStop() {
        assertEquals(mapOf("a" to 50L), serviceDurations(listOf(off(150)), 100, 200))
        assertEquals(mapOf("a" to 50L), serviceDurations(listOf(on(150)), 100, 200))
    }

    @Test fun overlappingServicesCountOnce() {
        val events = listOf(on(110), on(120, cls = "t"), off(160), off(180, cls = "t"), on(10, "b"))
        assertEquals(mapOf("a" to 70L, "b" to 100L), serviceDurations(events, 100, 200))
    }

    @Test fun formats() {
        assertEquals("1.5 MB", formatBytes(1_500_000))
        assertEquals("2 KB", formatBytes(2_000))
        assertEquals("1 小時 1 分", formatDuration(3_660_000))
        assertEquals("1 分 5 秒", formatDuration(65_000))
    }
}
