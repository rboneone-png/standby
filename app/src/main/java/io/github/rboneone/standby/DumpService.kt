package io.github.rboneone.standby

import android.os.ParcelFileDescriptor
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/** 由 Shizuku 以 shell 身分執行。只接受固定的指令代碼，不執行任意指令。 */
class DumpService : IDumpService.Stub() {
    override fun destroy() {
        exitProcess(0)
    }

    /** 只授權本 App 使用情形存取權；使用者按下按鈕時才執行。 */
    override fun grantUsageAccess() {
        val exit = ProcessBuilder(
            "appops", "set", "io.github.rboneone.standby", "GET_USAGE_STATS", "allow"
        ).start().waitFor()
        check(exit == 0) { "appops exit $exit" }
    }

    override fun dump(which: Int): ParcelFileDescriptor {
        val command = when (which) {
            BATTERY_STATS -> listOf("dumpsys", "batterystats", "--charged")
            ALARMS -> listOf("dumpsys", "alarm")
            else -> throw IllegalArgumentException("unknown dump $which")
        }
        // 輸出可能有數 MB，超過 Binder 上限，因此用管道傳回
        val (read, write) = ParcelFileDescriptor.createPipe()
        thread {
            runCatching {
                ParcelFileDescriptor.AutoCloseOutputStream(write).use { out ->
                    val process = ProcessBuilder(command).redirectErrorStream(true).start()
                    process.inputStream.use { it.copyTo(out) }
                    process.waitFor()
                }
            }
        }
        return read
    }

    companion object {
        const val BATTERY_STATS = 1
        const val ALARMS = 2
    }
}
