package io.github.rboneone.standby

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DumpParserTest {
    private val stats = """
        Statistics since last charge:
          Time on battery: 8h 1m 2s 3ms (99.9%) realtime, 1h 0m 0s 0ms (12.5%) uptime
          Screen off discharge: 210 mAh
          All kernel wake locks:
          Kernel Wake lock PowerManagerService.WakeLocks: 1h 2s 5ms (12 times) realtime
          Kernel Wake lock [timerfd]   : 3s 0ms (4 times) realtime
          All partial wake locks:
          Wake lock u0a123 *job*/com.x/.Sync: 5m 3s 200ms (100 times) max=900 actual=303200 realtime
          Wake lock 1000 *alarm*: 10s 0ms (7 times) realtime
          Wake lock u0a144 GCM_READ realtime
          All wakeup reasons:
          Wakeup reason 57:qcom,smd: wifi: 1s 200ms (30 times) realtime
          Wakeup reason unknown: 9s 0ms (2 times) realtime
    """.trimIndent()

    @Test fun parsesBatteryStats() {
        val r = parseBatteryStats(stats.lineSequence())
        assertEquals(2, r.summary.size)
        assertEquals(WakeSource(10123, "*job*/com.x/.Sync", 303_200, 100), r.appWakeLocks[0])
        assertEquals(1000, r.appWakeLocks[1].uid)
        assertEquals("PowerManagerService.WakeLocks", r.kernelWakeLocks[0].name)
        assertEquals(3_602_005, r.kernelWakeLocks[0].ms)
        assertEquals("[timerfd]", r.kernelWakeLocks[1].name)
        assertEquals("57:qcom,smd: wifi", r.wakeupReasons[0].name)
    }

    // 取自 Android 16 模擬器的實際輸出格式
    @Test fun parsesPowerUse() {
        val dump = listOf(
            "  Estimated power use (mAh):",
            "    Capacity: 10.0, Computed drain: 0, actual drain: 0",
            "    Global",
            "      cpu: 0.000283 apps: 0.000257 duration: 10s 190ms ",
            "      (on battery, screen off/doze)",
            "      cpu: 0.000283 apps: 0.000257 duration: 10s 190ms ",
            "  UID u0a147: 5.0 bg: 1.0 fgs: 4.0 (10s 546ms) ",
            "      cpu=1.0 cpu:fgs=1.0 sensors=4.0 sensors:bg=1.0",
            "      (on battery, screen on) sensors=3.5 sensors:bg=1.0",
            "      (on battery, screen off/doze) cpu=1.0 cpu:fgs=1.0 sensors=0.5 sensors:fgs=0.5",
            "",
            "  UID 1000: 2.0 bg: 2.0 ",
            "      cpu=2.0 cpu:bg=2.0",
            "      (on battery, screen off/doze) cpu=2.0 cpu:bg=2.0",
            "  UID u0a5: 0 ",
            "  All partial wake locks:",
            "  UID u0a999: 99.0",
        )
        assertEquals(
            listOf(PowerUse(1000, 2.0, 2.0), PowerUse(10147, 5.0, 1.5)),
            parseBatteryStats(dump.asSequence()).powerUse,
        )
    }

    @Test fun parsesAlarms() {
        val dump = """
          Alarm Stats:
          u0a12:com.foo +2s345ms running, 37 wakeups:
            +1s0ms 3 wakes 3 alarms, last -5m0s0ms:
          1000:android +1m2s0ms running, 90 wakeups:
          *ACTIVE* u0a12:com.foo +2s345ms running, 37 wakeups:
          u0a13:com.quiet +5ms running, 0 wakeups:
        """.trimIndent()
        assertEquals(
            listOf(AlarmWakeups("android", 90), AlarmWakeups("com.foo", 37)),
            parseAlarms(dump.lineSequence()),
        )
    }

    @Test fun parsesUids() {
        assertEquals(1_010_005, parseUid("u10a5"))
        assertEquals(1000, parseUid("u0s1000"))
        assertNull(parseUid("abc"))
    }
}
