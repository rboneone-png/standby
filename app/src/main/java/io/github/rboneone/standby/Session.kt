package io.github.rboneone.standby

/** 某一時刻的電池與時鐘狀態。 */
data class Snapshot(
    val wallMs: Long,
    val elapsedMs: Long, // 含睡眠
    val uptimeMs: Long,  // 不含深度睡眠
    val level: Int,      // 0..100
    val chargeUah: Long, // 0 表示裝置未提供
    val charging: Boolean,
    val bootCount: Int,
)

/** 一段熄屏待機。 */
data class Session(
    val startWallMs: Long,
    val durationMs: Long,
    val awakeMs: Long,
    val startLevel: Int,
    val endLevel: Int,
    val usedUah: Long, // 0 表示無資料
) {
    val dropPercent: Int get() = startLevel - endLevel
    val percentPerHour: Double get() = dropPercent * 3_600_000.0 / durationMs
    val deepSleepRatio: Double get() = 1.0 - awakeMs.toDouble() / durationMs
    val averageMa: Double? get() =
        if (usedUah > 0) usedUah / 1000.0 * 3_600_000.0 / durationMs else null

    /** 百分比符號不可放進 format 字串以外的部分，否則會丟出例外。 */
    fun levelText(): String =
        "電量 $startLevel% → $endLevel%（每小時 ${"%.2f".format(percentPerHour)}%）"

    fun toLine(): String =
        listOf(startWallMs, durationMs, awakeMs, startLevel, endLevel, usedUah).joinToString(",")

    companion object {
        const val MIN_DURATION_MS = 10 * 60_000L

        /** 太短、充過電或中途重開機的區間回傳 null。 */
        fun between(start: Snapshot, end: Snapshot, pluggedInBetween: Boolean): Session? {
            val duration = end.elapsedMs - start.elapsedMs
            if (pluggedInBetween || start.charging || end.charging) return null
            if (start.bootCount != end.bootCount || duration < MIN_DURATION_MS) return null
            if (end.level > start.level) return null
            val used = if (start.chargeUah > 0 && end.chargeUah > 0) {
                (start.chargeUah - end.chargeUah).coerceAtLeast(0)
            } else 0L
            return Session(
                startWallMs = start.wallMs,
                durationMs = duration,
                awakeMs = (end.uptimeMs - start.uptimeMs).coerceIn(0, duration),
                startLevel = start.level,
                endLevel = end.level,
                usedUah = used,
            )
        }

        fun fromLine(line: String): Session? {
            val v = line.split(",").mapNotNull { it.toLongOrNull() }
            if (v.size != 6 || v[1] <= 0) return null
            return Session(v[0], v[1], v[2], v[3].toInt(), v[4].toInt(), v[5])
        }
    }
}
