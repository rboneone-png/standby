package io.github.rboneone.standby

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 開機或更新 App 後恢復記錄。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val restart = intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (restart && Store(context).enabled) RecorderService.start(context)
    }
}
