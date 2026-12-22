package io.github.rboneone.standby

import android.app.AppOpsManager
import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.net.ConnectivityManager
import android.os.Process

data class Traffic(val name: String, val wifi: Long, val mobile: Long) {
    val total get() = wifi + mobile
}

data class Activity(val name: String, val ms: Long)

/** 一段期間的 App 排行；資料來自系統紀錄，查看時才讀取。 */
data class AppReport(val traffic: List<Traffic>, val services: List<Activity>)

fun hasUsageAccess(context: Context): Boolean {
    val ops = context.getSystemService(AppOpsManager::class.java)
    return ops.unsafeCheckOpNoThrow(
        AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName
    ) == AppOpsManager.MODE_ALLOWED
}

fun loadReport(context: Context, from: Long, to: Long): AppReport =
    AppReport(loadTraffic(context, from, to), loadServices(context, from, to))

@Suppress("DEPRECATION") // NetworkStatsManager 仍以舊的網路類型常數查詢
private fun loadTraffic(context: Context, from: Long, to: Long): List<Traffic> {
    val manager = context.getSystemService(NetworkStatsManager::class.java)
    fun byUid(type: Int): Map<Int, Long> {
        val result = HashMap<Int, Long>()
        val bucket = NetworkStats.Bucket()
        runCatching {
            manager.querySummary(type, null, from, to)?.use { stats ->
                while (stats.getNextBucket(bucket)) {
                    result.merge(bucket.uid, bucket.rxBytes + bucket.txBytes, Long::plus)
                }
            }
        }
        return result
    }
    val wifi = byUid(ConnectivityManager.TYPE_WIFI)
    val mobile = byUid(ConnectivityManager.TYPE_MOBILE)
    return (wifi.keys + mobile.keys)
        .map { Traffic(uidName(context, it), wifi[it] ?: 0, mobile[it] ?: 0) }
        .filter { it.total > 0 }
        .sortedByDescending { it.total }
}

private fun loadServices(context: Context, from: Long, to: Long): List<Activity> {
    val manager = context.getSystemService(UsageStatsManager::class.java)
    // 往前多讀一天，才能看到熄屏前就啟動的服務
    val source = manager.queryEvents(from - 24 * 3_600_000L, to) ?: return emptyList()
    val events = mutableListOf<ServiceEvent>()
    val event = UsageEvents.Event()
    while (source.getNextEvent(event)) {
        val started = when (event.eventType) {
            UsageEvents.Event.FOREGROUND_SERVICE_START -> true
            UsageEvents.Event.FOREGROUND_SERVICE_STOP -> false
            else -> continue
        }
        events.add(
            ServiceEvent(event.timeStamp, event.packageName, event.className ?: "", started)
        )
    }
    return serviceDurations(events, from, to)
        .map { (pkg, ms) -> Activity(appName(context, pkg), ms) }
        .sortedByDescending { it.ms }
}

private fun appName(context: Context, pkg: String): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(pkg)

private fun uidName(context: Context, uid: Int): String = when (uid) {
    NetworkStats.Bucket.UID_REMOVED -> "已移除的 App"
    NetworkStats.Bucket.UID_TETHERING -> "熱點分享"
    Process.SYSTEM_UID -> "Android 系統"
    0 -> "系統核心"
    else -> context.packageManager.getPackagesForUid(uid)?.firstOrNull()
        ?.let { appName(context, it) } ?: "UID $uid"
}
