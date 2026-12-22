package io.github.rboneone.standby

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.ParcelFileDescriptor
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku

enum class ShizukuState { NOT_RUNNING, NO_PERMISSION, READY }

fun shizukuState(): ShizukuState = runCatching {
    when {
        !Shizuku.pingBinder() -> ShizukuState.NOT_RUNNING
        Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED ->
            ShizukuState.NO_PERMISSION
        else -> ShizukuState.READY
    }
}.getOrDefault(ShizukuState.NOT_RUNNING)

fun dumpFile(context: Context, name: String) = File(File(context.cacheDir, "dumps"), name)

const val STATS_FILE = "batterystats.txt"
const val ALARM_FILE = "alarm.txt"

/** 綁定 Shizuku 使用者服務，執行 [block] 後解除。 */
private suspend fun <T> withDumpService(context: Context, block: suspend (IDumpService) -> T): T {
    val version = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode
    val args = Shizuku.UserServiceArgs(
        ComponentName(context.packageName, DumpService::class.java.name)
    ).daemon(false).processNameSuffix("dump").version(version.toInt())
    var connection: ServiceConnection? = null
    try {
        val service = withTimeout(20_000) {
            suspendCancellableCoroutine { waiting ->
                connection = object : ServiceConnection {
                    override fun onServiceConnected(name: ComponentName, binder: IBinder) {
                        if (waiting.isActive) waiting.resume(IDumpService.Stub.asInterface(binder))
                    }

                    override fun onServiceDisconnected(name: ComponentName) {
                        if (waiting.isActive) {
                            waiting.resumeWithException(IllegalStateException("Shizuku 服務中斷"))
                        }
                    }
                }.also { Shizuku.bindUserService(args, it) }
            }
        }
        return withContext(Dispatchers.IO) { block(service) }
    } finally {
        connection?.let { runCatching { Shizuku.unbindUserService(args, it, true) } }
    }
}

/** 透過 Shizuku 把系統傾印寫到快取檔案。 */
suspend fun collectDumps(context: Context) = withDumpService(context) { service ->
    dumpFile(context, "").mkdirs()
    for ((which, name) in listOf(
        DumpService.BATTERY_STATS to STATS_FILE, DumpService.ALARMS to ALARM_FILE,
    )) {
        ParcelFileDescriptor.AutoCloseInputStream(service.dump(which)).use { input ->
            dumpFile(context, name).outputStream().use { input.copyTo(it) }
        }
    }
}

suspend fun grantUsageAccess(context: Context) =
    withDumpService(context) { it.grantUsageAccess() }
