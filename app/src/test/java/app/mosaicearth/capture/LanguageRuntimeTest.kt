package app.mosaicearth.capture

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.IMultiInstanceInvalidationCallback
import androidx.room.IMultiInstanceInvalidationService
import androidx.room.MultiInstanceInvalidationService
import androidx.test.core.app.ApplicationProvider
import app.mosaicearth.capture.i18n.*
import app.mosaicearth.capture.local_training.LocalRuns
import app.mosaicearth.capture.photogrammetry.PhotogrammetryRuns
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32, 34], qualifiers = "en-rUS")
@ConscryptMode(ConscryptMode.Mode.OFF)
class LanguageRuntimeTest {
    // Robolectric bindService hands back a null ComponentName, which Room's
    // invalidation client rejects. Register a local binder before the activity
    // starts so database observers can register as they do on a device.
    private class RoomBindingRule : TestRule {
        override fun apply(base: Statement, description: Description): Statement = object : Statement() {
            override fun evaluate() {
                val app = ApplicationProvider.getApplicationContext<Application>()
                val binder = object : IMultiInstanceInvalidationService.Stub() {
                    override fun registerCallback(callback: IMultiInstanceInvalidationCallback, clientId: String): Int = clientId.hashCode()
                    override fun unregisterCallback(callback: IMultiInstanceInvalidationCallback, clientId: Int) = Unit
                    override fun broadcastInvalidation(clientId: Int, tables: Array<out String>?) = Unit
                }
                shadowOf(app).setComponentNameAndServiceForBindService(
                    ComponentName(app, MultiInstanceInvalidationService::class.java), binder)
                base.evaluate()
            }
        }
    }

    private val ui = createAndroidComposeRule<MainActivity>()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(RoomBindingRule()).around(ui)

    @Test fun menuAndRecreationPreserveRunningJobs() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        val project = UUID.randomUUID().toString()
        val id = UUID.randomUUID().toString()
        val brush = LocalRuns(app)
        val photo = PhotogrammetryRuns(app)
        brush.update(project, id, Report.TRAINING.wire, 55)
        photo.update(project, id, "photogrammetry", Report.NATIVE_SFM.wire, 38, true)
        val initialStage = photo.latest(project)!!
        val active = brush.status(project, id)!!
        val activity = ui.activity
        ui.onNodeWithText("New project").assertIsDisplayed()
        ui.onNodeWithContentDescription("App language").performClick()
        ui.onNodeWithText("简体中文").performClick()
        ui.onNodeWithText("新建项目").assertIsDisplayed()
        assertSame(activity, ui.activity)
        assertEquals(Language.SIMPLIFIED, app.languagePreference())
        assertEquals("正在训练", app.uiResources.reportText(active.stage))
        assertTrue(app.uiResources.reportText(initialStage.stage).contains("运动恢复结构"))
        assertEquals("2 个项目", app.uiResources.getQuantityString(R.plurals.project_count, 2, 2))
        assertEquals("重叠率理想（78%）· 请立即拍摄", app.uiResources.getString(R.string.optimal_manual, 78))
        ui.activityRule.scenario.recreate()
        ui.onNodeWithText("新建项目").assertIsDisplayed()
        ui.onNodeWithContentDescription("应用语言").performClick()
        ui.onNodeWithText("English").performClick()
        ui.onNodeWithText("New project").assertIsDisplayed()
        assertEquals("Training", app.uiResources.reportText(active.stage))
        assertEquals("1 project", app.uiResources.getQuantityString(R.plurals.project_count, 1, 1))
        assertEquals("3 projects", app.uiResources.getQuantityString(R.plurals.project_count, 3, 3))
        ui.onNodeWithContentDescription("App language").performClick()
        ui.onNodeWithText("System default").performClick()
        ui.waitForIdle()
        assertEquals(Language.SYSTEM, app.languagePreference())
        assertEquals(active, brush.status(project, id))
        assertEquals(initialStage, photo.latest(project))
    }
}
