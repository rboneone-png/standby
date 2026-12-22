package io.github.rboneone.standby

import android.content.Context
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** 在實際 Android 上開啟畫面；任何閃退都會讓測試失敗。 */
@RunWith(AndroidJUnit4::class)
class LaunchTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = Store(context)

    @get:Rule val compose = createEmptyComposeRule()

    @Before @After fun reset() {
        RecorderService.stop(context)
        store.enabled = false
        store.clear()
    }

    private fun launch() {
        ActivityScenario.launch(MainActivity::class.java).use { Thread.sleep(3000) }
    }

    @Test fun opensWithoutRecords() = launch()

    @Test fun opensWithRecords() {
        store.add(Session(0, 3_600_000, 600_000, 80, 78, 100_000))
        launch()
    }

    private fun shell(command: String) {
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand(command)
        android.os.ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    @Test fun showsRankingAfterGrantingAccess() {
        shell("appops set ${context.packageName} GET_USAGE_STATS allow")
        val now = System.currentTimeMillis()
        RecorderService.start(context)
        Thread.sleep(3000)
        assertTrue(hasUsageAccess(context))
        assertTrue(loadReport(context, now - 60_000, System.currentTimeMillis()).services.isNotEmpty())
        store.add(Session(now - 3_600_000, 3_600_000, 600_000, 80, 78, 100_000))
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("查看 App 排行 ›"))
            compose.onNodeWithText("查看 App 排行 ›").performClick()
            compose.waitUntil(10_000) {
                runCatching {
                    compose.onNode(hasScrollAction())
                        .performScrollToNode(hasText("網路流量（估計）"))
                }.isSuccess
            }
            // LazyColumn 只繪製可見項目，要捲到才找得到
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("前景服務執行時間"))
        }
    }

    @Test fun deepScreenExplainsShizukuWhenNotRunning() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText("深度分析（Shizuku）").performClick()
            compose.onNodeWithText("重新檢查").assertExists()
        }
    }

    @Test fun comparesAroundMarker() {
        store.markerMs = 0
        store.add(Session(0, 3_600_000, 600_000, 80, 78, 100_000))
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("設定比較點"))
            compose.onNodeWithText("設定比較點").performClick()
            compose.onNodeWithText("之後：尚無紀錄").assertExists()
            compose.onNode(hasScrollAction()).performScrollToNode(hasText("匯出紀錄（CSV）"))
        }
        store.markerMs = 0
    }

    @Test fun opensWhileRecording() {
        store.enabled = true
        launch()
    }
}
