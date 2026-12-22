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
            // 喚醒鎖時間只在未充電且熄屏時累計
            shell("input keyevent KEYCODE_SLEEP")
            Thread.sleep(2000)
            val lock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "standby:test")
            lock.acquire(20_000)
            Thread.sleep(8000)
            lock.release()
            Thread.sleep(1000)
            val dump = shell("dumpsys batterystats --charged")
            val stats = parseBatteryStats(dump.lineSequence())
            // 系統實際印出的喚醒鎖區段，每一行都必須解析得出來
            val section = dump.lines()
                .dropWhile { it.trim() != "All partial wake locks:" }
                .drop(1)
                .takeWhile { it.trim().startsWith("Wake lock ") || it.trim().startsWith("TOTAL ") }
                .filter { it.trim().startsWith("Wake lock ") }
            val context = dump.lines()
                .filter { "Wake lock" in it || "wake lock" in it || "screen off" in it }
                .take(40).joinToString("\n")
            // 時間為 0 的項目只印名稱，本來就不列入
            val timed = section.filter { "times)" in it }
            assertTrue(
                "no timed wake lock:\n" + section.joinToString("\n") + "\n---\n" + context,
                timed.isNotEmpty(),
            )
            val unparsed = timed.filter { parseBatteryStats(sequenceOf(it)).appWakeLocks.isEmpty() }
            assertTrue("unparsed:\n" + unparsed.joinToString("\n"), unparsed.isEmpty())
            assertTrue(
                "power use not parsed:\n" +
                    dump.substringAfter("Estimated power use", "(section missing)").lines()
                        .take(60).joinToString("\n") { it.ifBlank { "<blank>" } },
                stats.powerUse.isNotEmpty(),
            )
            assertTrue("no summary", stats.summary.isNotEmpty())
            val alarms = shell("dumpsys alarm")
            assertTrue(
                "alarms not parsed:\n" + alarms.substringAfter("Alarm Stats:").take(1500),
                parseAlarms(alarms.lineSequence()).isNotEmpty(),
            )
        } finally {
            shell("dumpsys battery reset")
            shell("input keyevent KEYCODE_WAKEUP")
            shell("wm dismiss-keyguard")
        }
    }
}
