package io.github.rboneone.standby

import java.util.Locale

data class ServiceEvent(val timeMs: Long, val pkg: String, val cls: String, val started: Boolean)

/**
 * 各 App 在 [from, to] 內有前景服務執行的時間。同一 App 多個服務重疊時只算一次。
 * 只有停止事件者，視為區間開始前就在執行。
 */
fun serviceDurations(events: List<ServiceEvent>, from: Long, to: Long): Map<String, Long> {
    val open = HashMap<Pair<String, String>, Long>()
    val seen = HashSet<Pair<String, String>>()
    val spans = HashMap<String, MutableList<LongRange>>()
    fun add(pkg: String, start: Long, end: Long) {
        val a = maxOf(start, from)
        val b = minOf(end, to)
        if (b > a) spans.getOrPut(pkg) { mutableListOf() }.add(a..b)
    }
    for (e in events.sortedBy { it.timeMs }) {
        val key = e.pkg to e.cls
        val first = seen.add(key)
        if (e.started) {
            open.getOrPut(key) { e.timeMs }
        } else {
            val start = open.remove(key) ?: if (first) from else continue
            add(e.pkg, start, e.timeMs)
        }
    }
    open.forEach { (key, start) -> add(key.first, start, to) }
    return spans.mapValues { (_, list) ->
        var total = 0L
        var coveredTo = Long.MIN_VALUE
        for (span in list.sortedBy { it.first }) {
            val start = maxOf(span.first, coveredTo)
            if (span.last > start) total += span.last - start
            coveredTo = maxOf(coveredTo, span.last)
        }
        total
    }
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1_000_000 -> String.format(Locale.US, "%.1f MB", bytes / 1e6)
    bytes >= 1_000 -> String.format(Locale.US, "%.0f KB", bytes / 1e3)
    else -> "$bytes B"
}

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    return when {
        s >= 3600 -> "${s / 3600} 小時 ${s % 3600 / 60} 分"
        s >= 60 -> "${s / 60} 分 ${s % 60} 秒"
        else -> "$s 秒"
    }
}
