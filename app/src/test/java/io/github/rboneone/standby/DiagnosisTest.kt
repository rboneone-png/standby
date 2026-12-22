package io.github.rboneone.standby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DiagnosisTest {
    private val hour = 3_600_000L
    private fun session(hours: Long, awake: Long, drop: Int) =
        Session(0, hours * hour, awake, 80, 80 - drop, 0)

    private fun titles(list: List<Finding>) = list.joinToString { it.title }

    @Test fun healthySessionIsNormal() {
        assertEquals("待機耗電正常", titles(diagnoseSession(session(8, hour / 2, 4))))
    }

    @Test fun flagsAwakeTrafficAndServices() {
        val t = titles(
            diagnoseSession(session(2, hour, 6), 20_000_000, listOf("Busy" to 2 * hour, "Brief" to 60_000L))
        )
        assertTrue(t, "耗電高" in t && "深度睡眠 50%" in t && "行動流量大" in t && "Busy 整段" in t)
        assertTrue(t, "Brief" !in t)
    }

    @Test fun flagsWakeSources() {
        val stats = BatteryStatsReport(
            listOf("Time on battery screen off: 1h 0m 0s 0ms (50.0%) realtime, 9s 0ms uptime"),
            listOf(WakeSource(10001, "sync", 6 * 60_000, 3), WakeSource(10002, "tiny", 1000, 1)),
            emptyList(),
            listOf(WakeSource(null, "57:qcom,wlan", 10, 500)),
        )
        val t = titles(
            diagnoseDumps(stats, listOf(AlarmWakeups("p", 100)), 2 * hour, { "App${it.uid}" }, { it })
        )
        assertTrue(t, "App10001 讓 CPU 清醒 10%" in t && "p 頻繁" in t && "Wi-Fi" in t)
        assertTrue(t, "App10002" !in t)
    }

    @Test fun averagesByDuration() {
        val a = average(listOf(session(1, 0, 3), session(3, hour, 1)))!!
        assertEquals(1.0, a.percentPerHour, 1e-9)
        assertEquals(0.75, a.deepSleep, 1e-9)
        assertNull(average(emptyList()))
    }

    @Test fun writesCsv() {
        val lines = toCsv(listOf(session(2, hour, 4))).trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[1], lines[1].endsWith(",120,80,76,2.00,50,"))
    }
}
