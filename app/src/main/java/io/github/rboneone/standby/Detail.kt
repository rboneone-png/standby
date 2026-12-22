package io.github.rboneone.standby

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TOP = 15

@Composable
fun DetailScreen(
    session: Session,
    hasAccess: Boolean,
    modifier: Modifier,
    onAccessChanged: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val report by produceState<AppReport?>(null, session, hasAccess) {
        value = if (!hasAccess) null else withContext(Dispatchers.IO) {
            loadReport(context, session.startWallMs, session.startWallMs + session.durationMs)
        }
    }
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item { OutlinedButton(onClick = onBack) { Text("返回") } }
        item { Text(session.levelText(), style = MaterialTheme.typography.titleMedium) }
        val data = report
        items(
            diagnoseSession(
                session,
                data?.traffic?.sumOf { it.mobile } ?: 0,
                data?.services.orEmpty()
                    .filter { it.name != context.getString(R.string.app_name) }
                    .map { it.name to it.ms },
            )
        ) { FindingCard(it) }
        if (!hasAccess) {
            item {
                Text("需要「使用情形存取權」才能看到各 App 的活動。若開關是灰色的：到 App 資訊頁右上角選單，點「允許受限制的設定」，再回來開啟。")
            }
            item {
                Button(onClick = {
                    context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                }) { Text("前往授權") }
            }
            item {
                if (shizukuState() == ShizukuState.READY) {
                    OutlinedButton(onClick = {
                        scope.launch {
                            try {
                                grantUsageAccess(context)
                                onAccessChanged()
                            } catch (e: Exception) {
                                error = "授權失敗：${e.message}"
                            }
                        }
                    }) { Text("用 Shizuku 授權") }
                } else {
                    Text("也可以先到「深度分析」啟動並授權 Shizuku，再回來用一鍵授權。")
                }
            }
            error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
            return@LazyColumn
        }
        if (data == null) {
            item { Text("讀取中…") }
            return@LazyColumn
        }
        item { Heading("網路流量（估計）") }
        if (data.traffic.isEmpty()) item { Text("沒有資料") }
        items(data.traffic.take(TOP)) {
            Line(it.name, "${formatBytes(it.total)}（行動 ${formatBytes(it.mobile)}）")
        }
        item { Heading("前景服務執行時間") }
        if (data.services.isEmpty()) item { Text("沒有資料（系統只保留最近幾天）") }
        items(data.services.take(TOP)) { Line(it.name, formatDuration(it.ms)) }
        item {
            Text(
                "以上是活動線索，不等於耗電量。流量依系統的時段統計換算，短區間誤差較大。",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
fun FindingCard(finding: Finding) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(finding.title, style = MaterialTheme.typography.titleSmall)
            Text(finding.advice, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun Heading(text: String) =
    Text(text, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)

@Composable
fun Line(name: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(name, Modifier.weight(1f))
        Text(value)
    }
}
