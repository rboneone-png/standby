package io.github.rboneone.standby

/** 一個喚醒來源：[uid] 為 null 表示系統層級（核心、喚醒原因）。 */
data class WakeSource(val uid: Int?, val name: String, val ms: Long, val count: Int)

/** 鬧鐘喚醒次數，依套件彙總。 */
data class AlarmWakeups(val pkg: String, val count: Int)

/** 系統估算的單一 UID 耗電量；[screenOffMah] 是其中熄屏時的部分。 */
data class PowerUse(val uid: Int, val mah: Double, val screenOffMah: Double = 0.0)

data class BatteryStatsReport(
    val summary: List<String>,
    val appWakeLocks: List<WakeSource>,
    val kernelWakeLocks: List<WakeSource>,
    val wakeupReasons: List<WakeSource>,
    val powerUse: List<PowerUse> = emptyList(),
)

private const val DURATION = """((?:\d+(?:ms|d|h|m|s) )+)"""
private val APP_LOCK = Regex("""^\s*Wake lock (\S+) (.+): $DURATION\((\d+) times\)""")
private val KERNEL_LOCK = Regex("""^\s*Kernel Wake lock (.+?)\s*: $DURATION\((\d+) times\)""")
private val REASON = Regex("""^\s*Wakeup reason (.+): $DURATION\((\d+) times\)""")
private val POWER_UID = Regex("""^\s*UID (\S+): ([0-9.]+(?:E-?\d+)?)""", RegexOption.IGNORE_CASE)
// 只取元件總量（cpu=、sensors=…）；cpu:fg= 之類是細項，不可重複加總
private val COMPONENT = Regex("""\s[a-z_]+=([0-9.]+(?:E-?\d+)?)""")
private const val SCREEN_OFF_LINE = "(on battery, screen off"
private val PART = Regex("""(\d+)(ms|d|h|m|s)""")
private val SUMMARY_PREFIXES = listOf(
    "Time on battery:", "Time on battery screen off:", "Total run time:",
    "Screen off discharge:", "Device deep doze time:", "Device light doze time:",
    "Screen off doze time:",
)

fun parseDuration(text: String): Long = PART.findAll(text).sumOf {
    val n = it.groupValues[1].toLong()
    n * when (it.groupValues[2]) {
        "d" -> 86_400_000L
        "h" -> 3_600_000L
        "m" -> 60_000L
        "s" -> 1_000L
        else -> 1L
    }
}

/** 解析 dumpsys 印出的 UID：1000、u0a123、u10s1000 等。 */
fun parseUid(text: String): Int? {
    text.toIntOrNull()?.let { return it }
    val m = Regex("""u(\d+)([asi])(\d+)""").matchEntire(text) ?: return null
    val (user, kind, id) = m.destructured
    val appId = when (kind) {
        "a" -> 10_000 + id.toInt()
        "i" -> 99_000 + id.toInt()
        else -> id.toInt()
    }
    return user.toInt() * 100_000 + appId
}

fun parseBatteryStats(lines: Sequence<String>): BatteryStatsReport {
    val summary = LinkedHashMap<String, String>()
    val apps = LinkedHashMap<Pair<Int?, String>, WakeSource>()
    val kernel = LinkedHashMap<String, WakeSource>()
    val reasons = LinkedHashMap<String, WakeSource>()
    val power = LinkedHashMap<Int, PowerUse>()
    var powerIndent = -1 // 「Estimated power use」區段的縮排；-1 表示不在區段內
    var powerUid: Int? = null
    for (line in lines) {
        val trimmed = line.trim()
        val indent = line.indexOfFirst { !it.isWhitespace() }
        if (trimmed.startsWith("Estimated power use")) {
            powerIndent = indent
            powerUid = null
        } else if (powerIndent >= 0 && trimmed.isNotEmpty()) {
            val uidLine = POWER_UID.find(line)
            // Android 16 的 UID 行與標題同一縮排，所以不能只看縮排判斷區段結束
            if (indent < powerIndent || (indent == powerIndent && uidLine == null)) {
                powerIndent = -1
            } else if (uidLine != null) {
                val uid = parseUid(uidLine.groupValues[1])
                val mah = uidLine.groupValues[2].toDoubleOrNull()
                powerUid = uid?.takeIf { mah != null && mah > 0 && it !in power }
                powerUid?.let { power[it] = PowerUse(it, mah!!) }
            } else if (trimmed.startsWith(SCREEN_OFF_LINE)) {
                powerUid?.let { uid ->
                    val off = COMPONENT.findAll(trimmed.substringAfter(')'))
                        .sumOf { it.groupValues[1].toDoubleOrNull() ?: 0.0 }
                    power[uid] = power.getValue(uid).copy(screenOffMah = off)
                }
            }
        }
        SUMMARY_PREFIXES.firstOrNull { trimmed.startsWith(it) }?.let {
            summary.putIfAbsent(it, trimmed)
        }
        APP_LOCK.find(line)?.let { m ->
            val (uidText, name, time, count) = m.destructured
            val uid = parseUid(uidText)
            apps.putIfAbsent(uid to name, WakeSource(uid, name, parseDuration(time), count.toInt()))
        }
        KERNEL_LOCK.find(line)?.let { m ->
            val (name, time, count) = m.destructured
            kernel.putIfAbsent(name, WakeSource(null, name, parseDuration(time), count.toInt()))
        }
        REASON.find(line)?.let { m ->
            val (name, time, count) = m.destructured
            reasons.putIfAbsent(name, WakeSource(null, name, parseDuration(time), count.toInt()))
        }
    }
    fun sorted(map: Map<*, WakeSource>) = map.values.sortedByDescending { it.ms }
    return BatteryStatsReport(
        summary.values.toList(),
        sorted(apps),
        sorted(kernel),
        reasons.values.sortedByDescending { it.count },
        power.values.sortedWith(
            compareByDescending<PowerUse> { it.screenOffMah }.thenByDescending { it.mah }
        ),
    )
}

private val ALARM_APP = Regex(
    """^\s*(?:\*ACTIVE\* )?(u\d+[asi]\d+|\d+):(\S+) \+?\S+ running, (\d+) wakeups:"""
)

fun parseAlarms(lines: Sequence<String>): List<AlarmWakeups> {
    // 同一 App 可能在不同段落重複出現，取最大值避免重複累加
    val counts = HashMap<Pair<String, String>, Int>()
    for (line in lines) {
        val (uid, pkg, count) = ALARM_APP.find(line)?.destructured ?: continue
        counts.merge(uid to pkg, count.toInt(), ::maxOf)
    }
    return counts.entries
        .filter { it.value > 0 }
        .map { AlarmWakeups(it.key.second, it.value) }
        .sortedByDescending { it.count }
}
