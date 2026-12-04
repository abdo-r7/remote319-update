package com.noor.launcher.widgets

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.di.WidgetHostModule
import com.noor.launcher.core.data.widgets.SmartToolsRepository
import com.noor.launcher.core.data.widgets.WidgetHost
import com.noor.launcher.core.data.widgets.WidgetProvider
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetSize
import com.noor.launcher.core.testing.FakeWidgetHost
import com.noor.launcher.core.testing.testWidgetProvider
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.HiltTestApplication
import dagger.hilt.android.testing.UninstallModules
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import javax.inject.Inject

/**
 * Adding another app's widget through the screens Android requires, with Android's widget service
 * played by a fake: allowed before, consent given or refused, the widget's own setup finished or
 * abandoned. A widget not added never stays bound.
 */
@HiltAndroidTest
@UninstallModules(WidgetHostModule::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = HiltTestApplication::class)
class AddWidgetActivityTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    private val music = testWidgetProvider("sample.music", "Player", appLabel = "Music", columns = 4, rows = 1)
    private val notes = testWidgetProvider("sample.notes", "Note", appLabel = "Notes", configures = true)

    @BindValue
    @JvmField
    val host: WidgetHost = FakeWidgetHost(listOf(music, notes))
    private val fake get() = host as FakeWidgetHost

    @Inject
    lateinit var tools: SmartToolsRepository

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Before
    fun setUp() = hilt.inject()

    private fun launch(provider: WidgetProvider, size: WidgetSize): ActivityController<AddWidgetActivity> =
        Robolectric.buildActivity(AddWidgetActivity::class.java, AddWidgetActivity.intent(context, provider, size)).setup().also { settle() }

    /** Lets database work finish and its results come back to the main thread. */
    private fun settle(until: () -> Boolean = { true }) {
        val deadline = System.currentTimeMillis() + 5_000
        do {
            shadowOf(Looper.getMainLooper()).idle()
            if (until()) break
            Thread.sleep(10)
        } while (System.currentTimeMillis() < deadline)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun widgets(): List<SmartWidget> = runBlocking { tools.widgets.first() }

    private fun ActivityController<AddWidgetActivity>.startedForResult(): Intent =
        checkNotNull(shadowOf(get()).nextStartedActivityForResult) { "nothing was started for a result" }.intent

    private fun ActivityController<AddWidgetActivity>.answer(request: Intent, resultCode: Int) {
        shadowOf(get()).receiveResult(request, resultCode, null)
        settle { get().isFinishing }
    }

    @Test
    fun `a widget the user allowed before is added at once`() {
        fake.allowBinding = true

        val activity = launch(music, WidgetSize.SLIM).get()
        settle { activity.isFinishing }

        assertThat(activity.isFinishing).isTrue()
        assertThat(shadowOf(activity).resultCode).isEqualTo(Activity.RESULT_OK)
        val added = widgets().single() as SmartWidget.App
        assertThat(added.provider).isEqualTo(music.flattened)
        assertThat(added.size).isEqualTo(WidgetSize.SLIM)
        assertThat(fake.isBound(added.appWidgetId)).isTrue()
    }

    @Test
    fun `otherwise Android asks the user, and the widget is added once they agree`() {
        val controller = launch(music, WidgetSize.MEDIUM)
        val request = controller.startedForResult()
        assertThat(request.action).isEqualTo(AppWidgetManager.ACTION_APPWIDGET_BIND)
        val id = request.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        assertThat(widgets()).isEmpty()

        fake.grant(id, music)
        controller.answer(request, Activity.RESULT_OK)

        val added = widgets().single() as SmartWidget.App
        assertThat(added.appWidgetId).isEqualTo(id)
        assertThat(added.size).isEqualTo(WidgetSize.MEDIUM)
        assertThat(controller.get().isFinishing).isTrue()
    }

    @Test
    fun `a refused consent gives the id back and adds nothing`() {
        val controller = launch(music, WidgetSize.MEDIUM)
        val request = controller.startedForResult()
        val id = request.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)

        controller.answer(request, Activity.RESULT_CANCELED)

        assertThat(widgets()).isEmpty()
        assertThat(fake.deleted).containsExactly(id)
        assertThat(fake.allocatedIds()).isEmpty()
        assertThat(controller.get().isFinishing).isTrue()
    }

    @Test
    fun `a widget with a setup screen is added when its setup is done`() {
        fake.allowBinding = true
        val controller = launch(notes, WidgetSize.SMALL)
        val setup = controller.startedForResult()
        assertThat(setup.action).isEqualTo(FakeWidgetHost.SETUP_ACTION)
        assertThat(widgets()).isEmpty()

        controller.answer(setup, Activity.RESULT_OK)

        val added = widgets().single() as SmartWidget.App
        assertThat(added.provider).isEqualTo(notes.flattened)
        assertThat(fake.setupRequests).containsExactly(added.appWidgetId)
    }

    @Test
    fun `backing out of the widget's setup gives the id back`() {
        fake.allowBinding = true
        val controller = launch(notes, WidgetSize.SMALL)
        val setup = controller.startedForResult()
        val id = setup.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)

        controller.answer(setup, Activity.RESULT_CANCELED)

        assertThat(widgets()).isEmpty()
        assertThat(fake.deleted).containsExactly(id)
    }

    @Test
    fun `a setup screen that will not open cancels the widget`() {
        fake.allowBinding = true
        fake.setupOpens = false

        val activity = launch(notes, WidgetSize.SMALL).get()
        settle { activity.isFinishing }

        assertThat(widgets()).isEmpty()
        assertThat(fake.deleted).hasSize(1)
        assertThat(activity.isFinishing).isTrue()
    }

    @Test
    fun `a widget whose app is gone ends at once, allocating nothing`() {
        fake.installed = listOf(notes)

        val activity = launch(music, WidgetSize.MEDIUM).get()

        assertThat(activity.isFinishing).isTrue()
        assertThat(fake.allocatedIds()).isEmpty()
        assertThat(widgets()).isEmpty()
    }

    @Test
    fun `closed while Android is asking, nothing stays bound`() {
        val controller = launch(music, WidgetSize.MEDIUM)
        val id = controller.startedForResult().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)

        controller.get().finish()
        controller.pause().stop().destroy()

        assertThat(fake.deleted).containsExactly(id)
        assertThat(widgets()).isEmpty()
    }
}
