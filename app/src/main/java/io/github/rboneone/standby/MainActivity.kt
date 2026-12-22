package io.github.rboneone.standby

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var store: Store
    private var sessions by mutableStateOf(emptyList<Session>())
    private var hasAccess by mutableStateOf(false)
    private var selected by mutableStateOf<Session?>(null)
    private var deep by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        store = Store(this)
        if (store.enabled) RecorderService.start(this)
        setContent {
            val colors = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()
            MaterialTheme(colorScheme = colors) { Screen() }
        }
    }

    override fun onResume() {
        super.onResume()
        sessions = store.sessions()
        hasAccess = hasUsageAccess(this)
    }

    @androidx.compose.runtime.Composable
    private fun Screen() {
        var enabled by remember { mutableStateOf(store.enabled) }
        val start = {
            store.enabled = true
            enabled = true
            RecorderService.start(this)
        }
        val askNotification = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { start() }

        Scaffold { insets ->
            if (deep) {
                BackHandler { deep = false }
                DeepScreen(Modifier.fillMaxSize().padding(insets)) { deep = false }
                return@Scaffold
            }
            val session = selected
            if (session != null) {
                BackHandler { selected = null }
                DetailScreen(
                    session,
                    hasAccess,
                    Modifier.fillMaxSize().padding(insets),
                    onAccessChanged = { hasAccess = hasUsageAccess(this@MainActivity) },
                ) { selected = null }
                return@Scaffold
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(insets),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    Text("待機耗電分析", style = MaterialTheme.typography.headlineSmall)
                    Text("版本 ${packageManager.getPackageInfo(packageName, 0).versionName}")
                }
                item {
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (enabled) {
                                store.enabled = false
                                store.pending = null
                                enabled = false
                                RecorderService.stop(this@MainActivity)
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                askNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else start()
                        },
                    ) { Text(if (enabled) "停止記錄" else "開始記錄") }
                }
                item {
                    OutlinedButton(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { deep = true },
                    ) { Text("深度分析（Shizuku）") }
                }
                item { SetupCard() }
                if (sessions.isEmpty()) {
                    item { Text("尚無紀錄。拔掉充電器，熄屏至少 10 分鐘後再回來查看。") }
                }
                items(sessions) { SessionCard(it) }
                if (sessions.isNotEmpty()) {
                    item {
                        OutlinedButton(onClick = {
                            store.clear()
                            sessions = emptyList()
                        }) { Text("清除紀錄") }
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun SetupCard() {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp)) {
                Text("小米／HyperOS 設定", style = MaterialTheme.typography.titleMedium)
                Text("請在 App 資訊頁開啟「自啟動」，並將省電策略設為「無限制」，否則記錄會中斷。")
                OutlinedButton(onClick = {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", packageName, null),
                        )
                    )
                }) { Text("開啟 App 資訊") }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun SessionCard(s: Session) {
        val time = SimpleDateFormat("MM/dd HH:mm", Locale.TAIWAN).format(Date(s.startWallMs))
        val minutes = s.durationMs / 60_000
        Card(Modifier.fillMaxWidth().clickable { selected = s }) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    "$time · ${minutes / 60} 小時 ${minutes % 60} 分",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(s.levelText())
                Text("深度睡眠 %.0f%%".format(s.deepSleepRatio * 100))
                s.averageMa?.let { Text("平均電流 %.0f mA".format(it)) }
                Text("查看 App 排行 ›", color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
