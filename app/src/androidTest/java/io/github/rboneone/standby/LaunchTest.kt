package io.github.rboneone.standby

import android.content.Context
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** 在實際 Android 上開啟畫面；任何閃退都會讓測試失敗。 */
@RunWith(AndroidJUnit4::class)
class LaunchTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val store = Store(context)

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

    @Test fun opensWhileRecording() {
        store.enabled = true
        launch()
    }
}
