package com.noor.launcher.core.data

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.widgets.RoomSmartToolsRepository
import com.noor.launcher.core.data.widgets.WidgetBinder
import com.noor.launcher.core.database.NoorDatabase
import com.noor.launcher.core.database.entity.FirstRunEntity
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.SmartToolsLayout
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetSize
import com.noor.launcher.core.testing.FakeWidgetHost
import com.noor.launcher.core.testing.testWidgetProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Smart Tools' widgets: the first-run stack, adding, arranging and removing, the steps of adding
 * another app's widget (consent, setup, cancelling), surviving a restart, and apps being removed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SmartToolsRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val weather = testWidgetProvider("com.weather", "Weather", columns = 4, rows = 2)
    private val notes = testWidgetProvider("com.notes", "Note", columns = 2, rows = 2, configures = true)
    private val host = FakeWidgetHost(listOf(weather, notes))
    private var db = run {
        context.deleteDatabase(DB)
        open()
    }
    private var repository = repositoryOn(db)
    private val binder get() = WidgetBinder(host, repository)

    private fun open(): NoorDatabase = Room.databaseBuilder(context, NoorDatabase::class.java, DB)
        .allowMainThreadQueries()
        .build()

    private fun repositoryOn(db: NoorDatabase) = RoomSmartToolsRepository(db.smartToolDao(), db.firstRunDao(), host)

    @After
    fun close() = db.close()

    private suspend fun widgets(): List<SmartWidget> = repository.widgets.first()

    @Test
    fun `a first run gets NOOR's stack once, and an emptied stack stays empty`() = runTest {
        repository.seedIfNeeded()
        assertThat(widgets().map { (it as SmartWidget.Noor).kind to it.size }).containsExactlyElementsIn(SmartToolsLayout.defaults).inOrder()
        assertThat(db.firstRunDao().isDone(FirstRunEntity.SMART_TOOLS)).isTrue()

        widgets().forEach { repository.remove(it.id) }
        repository.seedIfNeeded()
        assertThat(widgets()).isEmpty()
    }

    @Test
    fun `a restored backup's widgets are kept instead of the first-run stack`() = runTest {
        repository.addNoor(NoorWidgetKind.QURAN, WidgetSize.LARGE)
        repository.seedIfNeeded()
        assertThat(widgets().map { (it as SmartWidget.Noor).kind }).containsExactly(NoorWidgetKind.QURAN)
    }

    @Test
    fun `new widgets go on top, and the order and sizes can be changed`() = runTest {
        val clock = repository.addNoor(NoorWidgetKind.CLOCK, WidgetSize.SMALL)
        val prayer = repository.addNoor(NoorWidgetKind.PRAYER, WidgetSize.MEDIUM)
        assertThat(widgets().map { it.id }).containsExactly(prayer, clock).inOrder()

        repository.reorder(listOf(clock, prayer))
        assertThat(widgets().map { it.id }).containsExactly(clock, prayer).inOrder()

        repository.resize(prayer, WidgetSize.LARGE)
        assertThat(widgets().first { it.id == prayer }.size).isEqualTo(WidgetSize.LARGE)
        // A size the widget has no design for is refused.
        repository.resize(clock, WidgetSize.LARGE)
        assertThat(widgets().first { it.id == clock }.size).isEqualTo(WidgetSize.SMALL)
    }

    @Test
    fun `an app widget the user already allowed is added at once`() = runTest {
        host.allowBinding = true
        val step = binder.begin(weather, WidgetSize.MEDIUM)
        assertThat(step).isInstanceOf(WidgetBinder.Step.Added::class.java)
        val id = (step as WidgetBinder.Step.Added).appWidgetId
        assertThat(widgets()).containsExactly(SmartWidget.App(widgets().single().id, id, "com.weather/com.weather.Widget", 0, WidgetSize.MEDIUM))
        assertThat(host.bound.keys).containsExactly(id)
    }

    @Test
    fun `otherwise Android asks first, and only a yes adds the widget`() = runTest {
        val ask = binder.begin(weather, WidgetSize.MEDIUM) as WidgetBinder.Step.AskConsent
        assertThat(ask.request.action).isEqualTo(AppWidgetManager.ACTION_APPWIDGET_BIND)
        assertThat(ask.request.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)).isEqualTo(ask.appWidgetId)
        assertThat(widgets()).isEmpty()

        host.grant(ask.appWidgetId, weather)
        assertThat(binder.afterConsent(ask.appWidgetId, weather, WidgetSize.MEDIUM, granted = true)).isEqualTo(WidgetBinder.Step.Added(ask.appWidgetId))
        assertThat(widgets()).hasSize(1)
    }

    @Test
    fun `saying no gives the id back and adds nothing`() = runTest {
        val ask = binder.begin(weather, WidgetSize.MEDIUM) as WidgetBinder.Step.AskConsent
        assertThat(binder.afterConsent(ask.appWidgetId, weather, WidgetSize.MEDIUM, granted = false)).isEqualTo(WidgetBinder.Step.Cancelled)
        assertThat(widgets()).isEmpty()
        assertThat(host.deleted).containsExactly(ask.appWidgetId)
        assertThat(host.allocatedIds()).isEmpty()
    }

    @Test
    fun `a widget that needs its setup is added only once that is done`() = runTest {
        host.allowBinding = true
        val setUp = binder.begin(notes, WidgetSize.SMALL) as WidgetBinder.Step.SetUp
        assertThat(widgets()).isEmpty()
        assertThat(binder.afterSetup(setUp.appWidgetId, notes, WidgetSize.SMALL, done = true)).isEqualTo(WidgetBinder.Step.Added(setUp.appWidgetId))
        assertThat(widgets().map { (it as SmartWidget.App).appWidgetId }).containsExactly(setUp.appWidgetId)

        val again = binder.begin(notes, WidgetSize.SMALL) as WidgetBinder.Step.SetUp
        assertThat(binder.afterSetup(again.appWidgetId, notes, WidgetSize.SMALL, done = false)).isEqualTo(WidgetBinder.Step.Cancelled)
        assertThat(widgets()).hasSize(1)
        assertThat(host.deleted).containsExactly(again.appWidgetId)
    }

    @Test
    fun `widgets survive a restart, in their order and sizes`() = runTest {
        host.allowBinding = true
        repository.addNoor(NoorWidgetKind.TASBIH, WidgetSize.SMALL)
        val added = binder.begin(weather, WidgetSize.LARGE) as WidgetBinder.Step.Added
        val before = widgets()

        // NOOR's process ends and starts again: a new database connection and repository.
        db.close()
        db = open()
        repository = repositoryOn(db)
        repository.reconcile()

        assertThat(widgets()).isEqualTo(before)
        assertThat((widgets().first() as SmartWidget.App).appWidgetId).isEqualTo(added.appWidgetId)
        assertThat(host.deleted).isEmpty()
    }

    @Test
    fun `removing an app widget gives its id back to Android`() = runTest {
        host.allowBinding = true
        val added = binder.begin(weather, WidgetSize.MEDIUM) as WidgetBinder.Step.Added
        repository.remove(widgets().single().id)
        assertThat(widgets()).isEmpty()
        assertThat(host.deleted).containsExactly(added.appWidgetId)
    }

    @Test
    fun `an app's widgets leave Smart Tools when the app is removed`() = runTest {
        host.allowBinding = true
        binder.begin(weather, WidgetSize.MEDIUM)
        repository.addNoor(NoorWidgetKind.CLOCK, WidgetSize.SMALL)
        host.uninstall("com.weather")
        repository.reconcile()
        assertThat(widgets().map { it::class }).containsExactly(SmartWidget.Noor::class)
    }

    @Test
    fun `an id left over from an interrupted add goes back, but one still being added stays`() = runTest {
        val leftover = host.allocateId()
        val ask = binder.begin(weather, WidgetSize.MEDIUM) as WidgetBinder.Step.AskConsent
        repository.reconcile()
        assertThat(host.deleted).containsExactly(leftover)
        assertThat(host.allocatedIds().toList()).containsExactly(ask.appWidgetId)
    }

    @Test
    fun `a widget whose setup screen does not open is not added`() = runTest {
        host.allowBinding = true
        host.setupOpens = false
        val setUp = binder.begin(notes, WidgetSize.SMALL) as WidgetBinder.Step.SetUp
        val activity = org.robolectric.Robolectric.buildActivity(Activity::class.java).setup().get()
        assertThat(host.startConfiguration(activity, setUp.appWidgetId, 1)).isFalse()
        assertThat(binder.cancel(setUp.appWidgetId)).isEqualTo(WidgetBinder.Step.Cancelled)
        assertThat(widgets()).isEmpty()
    }

    @Test
    fun `the first run belongs to the database, so a restart keeps it done and a phone restored from a cloud backup gets its own`() = runTest {
        repository.seedIfNeeded()
        widgets().forEach { repository.remove(it.id) }

        // NOOR starts again on the same database: the emptied stack stays empty.
        db.close()
        db = open()
        repository = repositoryOn(db)
        repository.seedIfNeeded()
        assertThat(widgets()).isEmpty()

        // A new phone restored from a cloud backup: NOOR's settings come back, its database does not.
        db.close()
        context.deleteDatabase(DB)
        db = open()
        repository = repositoryOn(db)
        repository.seedIfNeeded()
        assertThat(widgets().map { (it as SmartWidget.Noor).kind to it.size }).containsExactlyElementsIn(SmartToolsLayout.defaults).inOrder()
    }

    private companion object {
        const val DB = "smart-tools-test.db"
    }
}
