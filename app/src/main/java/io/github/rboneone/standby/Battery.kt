package io.github.rboneone.standby

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import android.provider.Settings

fun takeSnapshot(context: Context): Snapshot? {
    val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?: return null
    val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
    if (level < 0 || scale <= 0) return null
    val manager = context.getSystemService(BatteryManager::class.java)
    val charge = manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
    return Snapshot(
        wallMs = System.currentTimeMillis(),
        elapsedMs = SystemClock.elapsedRealtime(),
        uptimeMs = SystemClock.uptimeMillis(),
        level = level * 100 / scale,
        chargeUah = if (charge > 0) charge.toLong() else 0L,
        charging = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0,
        bootCount = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0),
    )
}
