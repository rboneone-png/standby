package io.github.rboneone.standby

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

private const val TOP = 10

data class DeepReport(val stats: BatteryStatsReport, val alarms: List<AlarmWakeups>)

private fun readReport(context: Context) = DeepReport(
    dumpFile(context, STATS_FILE).useLines(block = ::parseBatteryStats),
    dumpFile(context, ALARM_FILE).useLines(block = ::parseAlarms),
)

@Composable
fun DeepScreen(modifier: Modifier, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(shizukuState()) }
    var report by remember { mutableStateOf<DeepReport?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        val received = Shizuku.OnBinderReceivedListener { state = shizukuState() }
        val dead = Shizuku.OnBinderDeadListener { state = shizukuState() }
        val result = Shizuku.OnRequestPermissionResultListener { _, _ -> state = shizukuState() }
        Shizuku.addBinderReceivedListenerSticky(received)
        Shizuku.addBinderDeadListener(dead)
        Shizuku.addRequestPermissionResultListener(result)
        onDispose {
            Shizuku.removeBinderReceivedListener(received)
            Shizuku.removeBinderDeadListener(dead)
            Shizuku.removeRequestPermissionResultListener(result)
        }
    }

    fun analyze() {
        busy = true
        error = null
        scope.launch {
            try {
                collectDumps(context)
                report = withContext(Dispatchers.IO) { readReport(context) }
            } catch (e: TimeoutCancellationException) {
                error = "Shizuku 沒有回應，請確認它仍在執行中。"
            } catch (e: Exception) {
                error = "讀取失敗：${e.message}"
            } finally {
                busy = false
            }
        }
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { OutlinedButton(onClick = onBack) { Text("返回") } }
        item { Text("深度分析", style = MaterialTheme.typography.headlineSmall) }
        when (state) {
            ShizukuState.NOT_RUNNING -> item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Shizuku 尚未執行。\n1. 安裝 Shizuku。\n2. 開啟開發人員選項中的「無線偵錯」。\n3. 在 Shizuku 內完成配對並按「啟動」。\n重新開機後需再啟動一次。")
                    Button(onClick = { state = shizukuState() }) { Text("重新檢查") }
                }
            }
            ShizukuState.NO_PERMISSION -> item {
                Button(onClick = { Shizuku.requestPermission(1) }) { Text("授權使用 Shizuku") }
            }
            ShizukuState.READY -> item {
                Button(onClick = ::analyze, enabled = !busy) {
                    Text(if (busy) "分析中…" else "開始分析")
                }
            }
        }
        error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
        report?.let { results(context, it) }
    }
}

private fun LazyListScope.results(context: Context, report: DeepReport) {
    val stats = report.stats
    item { Heading("判斷") }
    items(
        diagnoseDumps(
            stats,
            report.alarms,
            SystemClock.elapsedRealtime(),
            lockName = { it.uid?.let { uid -> uidName(context, uid) } ?: it.name },
            appName = { appName(context, it) },
        )
    ) { FindingCard(it) }
    item { Text("以下是系統上次重置統計（通常是上次充電）以來的累計。") }
    items(stats.summary) { Text(it, style = MaterialTheme.typography.bodySmall) }
    val hasScreenOff = stats.powerUse.any { it.screenOffMah > 0 }
    section(
        if (hasScreenOff) "熄屏耗電排行（上次充電以來）" else "耗電排行（上次充電以來，含亮屏）",
        stats.powerUse,
        limit = 15,
    ) {
        uidName(context, it.uid) to
            if (hasScreenOff) "${mah(it.screenOffMah)}（總 ${mah(it.mah)}）" else mah(it.mah)
    }
    item { Text("單位 mAh，系統估算值，適合比大小。", style = MaterialTheme.typography.bodySmall) }
    section("App 喚醒鎖（讓 CPU 不睡）", stats.appWakeLocks) {
        "${it.uid?.let { uid -> uidName(context, uid) } ?: "?"}\n${it.name}" to
            "${formatDuration(it.ms)} · ${it.count} 次"
    }
    section("鬧鐘喚醒（開機以來）", report.alarms) {
        appName(context, it.pkg) to "${it.count} 次"
    }
    section("系統核心喚醒鎖", stats.kernelWakeLocks) {
        it.name to "${formatDuration(it.ms)} · ${it.count} 次"
    }
    section("喚醒原因", stats.wakeupReasons) { it.name to "${it.count} 次" }
    item {
        Column(Modifier.fillMaxWidth()) {
            Text(
                "某一區塊沒有資料時，可能是小米的輸出格式不同，請分享原始資料回報。原始資料含已安裝 App 與帳號相關名稱，請勿公開張貼。",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = { shareDumps(context) }) { Text("分享原始資料") }
        }
    }
}

private fun mah(value: Double) = if (value < 0.1) "<0.1" else "%.1f".format(value)

private fun <T> LazyListScope.section(
    title: String,
    rows: List<T>,
    limit: Int = TOP,
    text: (T) -> Pair<String, String>,
) {
    item { Heading(title) }
    if (rows.isEmpty()) item { Text("沒有資料") }
    items(rows.take(limit)) {
        val (name, value) = text(it)
        Line(name, value)
    }
}

private fun shareDumps(context: Context) {
    val uris = ArrayList(
        listOf(STATS_FILE, ALARM_FILE).map {
            FileProvider.getUriForFile(context, "${context.packageName}.files", dumpFile(context, it))
        }
    )
    val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
        type = "text/plain"
        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        clipData = ClipData.newRawUri(null, uris[0]).apply { addItem(ClipData.Item(uris[1])) }
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "分享原始資料"))
}
