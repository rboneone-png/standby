package io.github.rboneone.standby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SessionTest {
    private val hour = 3_600_000L
    private val start = Snapshot(0, 0, 0, 80, 4_000_000, false, 1)
    private val end = Snapshot(2 * hour, 2 * hour, hour / 2, 76, 3_800_000, false, 1)

    @Test fun computesRates() {
        val s = Session.between(start, end, false)!!
        assertEquals(2.0, s.percentPerHour, 1e-9)
        assertEquals(0.75, s.deepSleepRatio, 1e-9)
        assertEquals(100.0, s.averageMa!!, 1e-9)
    }

    @Test fun rejectsInvalidRanges() {
        assertNull(Session.between(start, end, true))
        assertNull(Session.between(start, end.copy(charging = true), false))
        assertNull(Session.between(start, end.copy(bootCount = 2), false))
        assertNull(Session.between(start, end.copy(elapsedMs = 60_000), false))
        assertNull(Session.between(start, end.copy(level = 90), false))
    }

    @Test fun missingChargeCounterGivesNoCurrent() {
        assertNull(Session.between(start.copy(chargeUah = 0), end, false)!!.averageMa)
    }

    @Test fun formatsLevelText() {
        assertEquals("電量 80% → 76%（每小時 2.00%）", Session.between(start, end, false)!!.levelText())
    }

    @Test fun roundTripsThroughText() {
        val s = Session.between(start, end, false)!!
        assertEquals(s, Session.fromLine(s.toLine()))
        assertNull(Session.fromLine("broken"))
    }
}
