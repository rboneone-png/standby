package io.github.rboneone.standby

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 一項判斷結果與建議。門檻是經驗值，只用來指出優先檢查的方向。 */
data class Finding(val title: String, val advice: String)

private const val HOUR = 3_600_000.0

private fun pct(ratio: Double) = "${Math.round(ratio * 100)}%"

/**
 * 判斷單次熄屏紀錄。[mobileBytes] 為行動網路總流量；
 * [busyServices] 為其他 App 的前景服務名稱與執行時間。
 */
fun diagnoseSession(
    s: Session,
    mobileBytes: Long = 0,
    busyServices: List<Pair<String, Long>> = emptyList(),
): List<Finding> {
    val result = mutableListOf<Finding>()
    val rate = s.percentPerHour
    val asleep = s.deepSleepRatio
    if (s.durationMs < HOUR) {
        result += Finding("紀錄不到 1 小時", "電量以 1% 為單位，短紀錄誤差大，請以過夜紀錄為準。")
    }
    result += when {
        rate > 2.0 -> Finding("待機耗電高", "每小時超過 2%，請查看下方排行和深度分析。")
        rate > 1.0 -> Finding("待機耗電偏高", "每小時 1～2%，仍有改善空間。")
        else -> Finding("待機耗電正常", "每小時不超過 1%。")
    }
    if (asleep < 0.8) {
        result += Finding(
            "手機沒睡好（深度睡眠 ${pct(asleep)}）",
            "有 App 或系統不斷讓 CPU 清醒，請執行深度分析查看喚醒鎖。",
        )
    } else if (rate > 1.0) {
        result += Finding(
            "有深度睡眠但仍耗電",
            "常見原因是行動訊號弱、5G、熱點或藍牙裝置。可改用 Wi-Fi 或飛航模式比較。",
        )
    }
    if (mobileBytes * HOUR / s.durationMs > 5_000_000) {
        result += Finding(
            "熄屏時行動流量大（${formatBytes(mobileBytes)}）",
            "檢查流量排行前幾名的自動備份、同步和影片下載設定。",
        )
    }
    busyServices.filter { it.second >= s.durationMs * 0.9 }.take(3).forEach { (name, _) ->
        result += Finding("$name 整段時間都在背景執行", "不需要的話，在該 App 設定中關閉常駐功能或限制背景耗電。")
    }
    return result
}

/** 由系統統計判斷。[bootMs] 是開機至今時間，鬧鐘次數以此換算頻率。 */
fun diagnoseDumps(
    stats: BatteryStatsReport,
    alarms: List<AlarmWakeups>,
    bootMs: Long,
    lockName: (WakeSource) -> String,
    appName: (String) -> String,
): List<Finding> {
    val result = mutableListOf<Finding>()
    val screenOff = stats.summary
        .firstOrNull { it.startsWith("Time on battery screen off:") }
        ?.let { parseDuration(it.substringAfter(':').substringBefore('(')) } ?: 0L
    if (screenOff > 0) {
        stats.appWakeLocks.filter { it.ms > screenOff * 0.05 }.take(3).forEach {
            result += Finding(
                "${lockName(it)} 讓 CPU 清醒 ${pct(minOf(1.0, it.ms.toDouble() / screenOff))}",
                "喚醒鎖：${it.name}。可限制該 App 的背景耗電或更新它。",
            )
        }
    }
    if (bootMs > HOUR) {
        alarms.filter { it.count * HOUR / bootMs > 20 }.take(3).forEach {
            result += Finding(
                "${appName(it.pkg)} 頻繁喚醒手機（每小時約 ${Math.round(it.count * HOUR / bootMs)} 次）",
                "關閉它不必要的通知、定位或同步。",
            )
        }
    }
    stats.wakeupReasons.firstOrNull()?.let { top ->
        val name = top.name.lowercase()
        val source = when {
            listOf("wlan", "wifi").any { it in name } -> "Wi-Fi"
            listOf("modem", "qmi", "rmnet", "mpss", "ccci").any { it in name } -> "行動網路"
            listOf("bluetooth", "btif").any { it in name } -> "藍牙"
            else -> null
        }
        if (source != null) {
            result += Finding("最常見的喚醒來源是$source", "可暫時關閉$source 一晚，比較耗電差異。")
        }
    }
    if (result.isEmpty()) {
        result += Finding("未發現明顯異常", "沒有喚醒鎖或鬧鐘超過門檻。")
    }
    return result
}

/** 一組紀錄的整體表現，依時間長短加權。 */
data class Average(val count: Int, val hours: Double, val percentPerHour: Double, val deepSleep: Double)

fun average(sessions: List<Session>): Average? {
    val total = sessions.sumOf { it.durationMs }
    if (total <= 0) return null
    return Average(
        sessions.size,
        total / HOUR,
        sessions.sumOf { it.dropPercent } * HOUR / total,
        1.0 - sessions.sumOf { it.awakeMs }.toDouble() / total,
    )
}

fun toCsv(sessions: List<Session>): String = buildString {
    val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    appendLine("start,minutes,start_level,end_level,percent_per_hour,deep_sleep_percent,average_ma")
    for (s in sessions) {
        appendLine(
            listOf(
                time.format(Date(s.startWallMs)),
                s.durationMs / 60_000,
                s.startLevel,
                s.endLevel,
                String.format(Locale.US, "%.2f", s.percentPerHour),
                Math.round(s.deepSleepRatio * 100),
                s.averageMa?.let { Math.round(it) } ?: "",
            ).joinToString(",")
        )
    }
}
