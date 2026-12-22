package io.github.rboneone.standby

import android.content.Context
import java.io.File

/** 紀錄與進行中區間的儲存；起點寫入磁碟，行程被關閉也不遺失。 */
class Store(context: Context) {
    private val file = File(context.filesDir, "sessions.csv")
    private val prefs = context.getSharedPreferences("standby", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", false)
        set(value) = prefs.edit().putBoolean("enabled", value).apply()

    /** 比較點時間；0 表示未設定。 */
    var markerMs: Long
        get() = prefs.getLong("marker", 0)
        set(value) = prefs.edit().putLong("marker", value).apply()

    var pluggedSinceStart: Boolean
        get() = prefs.getBoolean("plugged", false)
        set(value) = prefs.edit().putBoolean("plugged", value).apply()

    var pending: Snapshot?
        get() {
            val v = prefs.getString("pending", null)?.split(",") ?: return null
            if (v.size != 7) return null
            return Snapshot(
                v[0].toLong(), v[1].toLong(), v[2].toLong(), v[3].toInt(),
                v[4].toLong(), v[5].toBoolean(), v[6].toInt(),
            )
        }
        set(s) {
            val text = s?.run {
                listOf(wallMs, elapsedMs, uptimeMs, level, chargeUah, charging, bootCount)
                    .joinToString(",")
            }
            prefs.edit().putString("pending", text).apply()
        }

    fun add(session: Session) = file.appendText(session.toLine() + "\n")

    /** 新的在前。 */
    fun sessions(): List<Session> =
        if (file.exists()) file.readLines().mapNotNull(Session::fromLine).asReversed()
        else emptyList()

    fun clear() {
        file.delete()
    }
}
