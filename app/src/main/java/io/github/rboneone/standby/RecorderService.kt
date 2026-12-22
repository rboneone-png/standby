package io.github.rboneone.standby

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.content.ContextCompat

/** 只在螢幕與電源事件時記錄，不輪詢、不持有 wakelock。 */
class RecorderService : Service() {
    private lateinit var store: Store

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> begin()
                Intent.ACTION_SCREEN_ON -> finish()
                Intent.ACTION_POWER_CONNECTED -> store.pluggedSinceStart = true
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_POWER_CONNECTED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else 0
        startForeground(1, notification(), type)
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterReceiver(receiver)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun begin() {
        store.pluggedSinceStart = false
        store.pending = takeSnapshot(this)
    }

    private fun finish() {
        val start = store.pending ?: return
        store.pending = null
        val end = takeSnapshot(this) ?: return
        Session.between(start, end, store.pluggedSinceStart)?.let(store::add)
    }

    private fun notification(): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("recorder", "待機記錄", NotificationManager.IMPORTANCE_MIN)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, "recorder")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("正在記錄待機耗電")
            .setContentIntent(open)
            .build()
    }

    companion object {
        fun start(context: Context) =
            ContextCompat.startForegroundService(context, Intent(context, RecorderService::class.java))

        fun stop(context: Context) {
            context.stopService(Intent(context, RecorderService::class.java))
        }
    }
}
