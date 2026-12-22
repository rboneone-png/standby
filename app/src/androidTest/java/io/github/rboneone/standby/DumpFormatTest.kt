package io.github.rboneone.standby

import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** 用實際 Android 的 dumpsys 輸出（shell 身分，與 Shizuku 相同）驗證解析器。 */
@RunWith(AndroidJUnit4::class)
class DumpFormatTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    private fun shell(command: String): String {
        val output = instrumentation.uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(output).use { it.reader().readText() }
    }

    @Test fun parsesRealDumps() {
        val power = instrumentation.targetContext.getSystemService(PowerManager::class.java)
        try {
            shell("dumpsys battery unplug")
            shell("dumpsys batterystats --reset")
            val lock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "standby:test")
            lock.acquire(10_000)
            Thread.sleep(3000)
            lock.release()
            val dump = shell("dumpsys batterystats --charged")
            val stats = parseBatteryStats(dump.lineSequence())
            assertTrue(
                "wake lock not parsed:\n" + dump.lines().filter { "standby" in it }.joinToString("\n"),
                stats.appWakeLocks.any { it.name == "standby:test" && it.ms >= 2000 },
            )
            assertTrue("no summary", stats.summary.isNotEmpty())
            val alarms = shell("dumpsys alarm")
            assertTrue(
                "alarms not parsed:\n" + alarms.substringAfter("Alarm Stats:").take(1500),
                parseAlarms(alarms.lineSequence()).isNotEmpty(),
            )
        } finally {
            shell("dumpsys battery reset")
        }
    }
}
