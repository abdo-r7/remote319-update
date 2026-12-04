package com.noor.launcher.feature.widgets

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.widgets.BatteryState
import com.noor.launcher.core.data.widgets.WidgetProvider
import com.noor.launcher.core.designsystem.theme.NoorTheme
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.NoorWidgetKind
import com.noor.launcher.core.model.SmartWidget
import com.noor.launcher.core.model.WidgetSize
import com.noor.launcher.core.testing.FakeIconRepository
import com.noor.launcher.core.testing.FakeWidgetHost
import com.noor.launcher.core.testing.testWidgetProvider
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.LocalIconRepository
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Smart Tools driven the way a finger and TalkBack drive it: Edit and Done, the add button, the
 * remove badge, a long press for the menu, dragging to reorder, the closing swipe, the widget menu
 * and the gallery.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class SmartToolsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun text(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private val clock = SmartWidget.Noor(1, NoorWidgetKind.CLOCK, WidgetSize.SMALL)
    private val battery = SmartWidget.Noor(2, NoorWidgetKind.BATTERY, WidgetSize.SMALL)
    private val prayer = SmartWidget.Noor(3, NoorWidgetKind.PRAYER, WidgetSize.MEDIUM)
    private val now = ZonedDateTime.of(2026, 12, 3, 10, 22, 0, 0, ZoneId.of("Africa/Cairo"))

    private var state by mutableStateOf(
        SmartToolsUiState(
            loaded = true,
            widgets = listOf(clock, battery, prayer),
            now = now,
            battery = BatteryState(percent = 76, charging = false, full = false, source = null, minutesToFull = null),
        ),
    )
    private var editing by mutableStateOf(false)
    private var menu: SmartWidget? = null
    private var removed: SmartWidget? = null
    private var reordered: List<Long>? = null
    private var added = 0
    private var closed = 0
    private var searched = 0
    private val opened = mutableListOf<String>()

    private fun label(widget: SmartWidget) = text((widget as SmartWidget.Noor).kind.nameRes)

    @Composable
    private fun Themed(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalAppearance provides NoorSettings().appearance, LocalIconRepository provides FakeIconRepository()) {
            NoorTheme(content = content)
        }
    }

    private fun showPanel() {
        compose.setContent {
            Themed {
                SmartToolsScreen(
                    state = state,
                    editing = editing,
                    frame = frameFor(408f),
                    host = FakeWidgetHost(),
                    actions = WidgetActions(
                        openIslamic = { opened += it },
                        openSettings = { opened += it },
                        openClock = { opened += "clock" },
                        openBatteryUsage = { opened += "battery" },
                        tapTasbih = {},
                    ),
                    callbacks = SmartToolsCallbacks(
                        onClose = { closed++ },
                        onSearch = { searched++ },
                        onEditingChange = { editing = it },
                        onAdd = { added++ },
                        onMenu = { menu = it },
                        onRemove = { removed = it },
                        onReorder = { reordered = it },
                    ),
                    labelOf = ::label,
                )
            }
        }
        compose.waitForIdle()
    }

    /** A widget's own node: the one TalkBack offers its arranging actions on. */
    private fun widget(widget: SmartWidget): SemanticsNodeInteraction {
        val remove = text(R.string.tools_remove_named, label(widget))
        return compose.onNode(
            SemanticsMatcher("offers \"$remove\"") { node ->
                node.config.getOrNull(SemanticsActions.CustomActions)?.any { it.label == remove } == true
            },
        )
    }

    @Test
    fun `Edit starts arranging and Done ends it`() {
        showPanel()

        compose.onNodeWithText(text(R.string.tools_edit)).performClick()
        assertThat(editing).isTrue()

        compose.onNodeWithText(text(R.string.tools_done)).performClick()
        assertThat(editing).isFalse()
    }

    @Test
    fun `while arranging, the add button opens the gallery`() {
        editing = true
        showPanel()

        compose.onNodeWithContentDescription(text(R.string.tools_add)).performClick()

        assertThat(added).isEqualTo(1)
    }

    @Test
    fun `while arranging, a widget's badge removes it`() {
        editing = true
        showPanel()

        compose.onNodeWithContentDescription(text(R.string.tools_remove_named, label(battery))).performClick()

        assertThat(removed).isEqualTo(battery)
    }

    @Test
    fun `while arranging, a tap opens the widget's menu instead of the widget`() {
        editing = true
        showPanel()

        widget(battery).performClick()

        assertThat(menu).isEqualTo(battery)
        assertThat(opened).isEmpty()
    }

    @Test
    fun `a tap opens what the widget shows`() {
        showPanel()

        widget(battery).performClick()

        assertThat(opened).containsExactly("battery")
        assertThat(menu).isNull()
    }

    @Test
    fun `a long press opens the widget's menu, and the widget does not also open`() {
        showPanel()

        widget(battery).performTouchInput { longClick() }

        assertThat(menu).isEqualTo(battery)
        assertThat(opened).isEmpty()
        assertThat(editing).isFalse()
    }

    @Test
    fun `dragging a widget onto another moves it there and starts arranging`() {
        showPanel()
        val start = widget(clock).fetchSemanticsNode().boundsInRoot.center
        val target = widget(prayer).fetchSemanticsNode().boundsInRoot.center

        compose.onRoot().performTouchInput {
            down(start)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveTo(start + Offset(0f, viewConfiguration.touchSlop * 2.5f))
            moveTo(target)
            advanceEventTime(100)
            up()
        }
        compose.waitForIdle()

        assertThat(editing).isTrue()
        // The clock took the prayer card's place; the battery, alone on its row now, moved up.
        assertThat(reordered).containsExactly(battery.id, prayer.id, clock.id).inOrder()
        assertThat(opened).isEmpty()
    }

    @Test
    fun `TalkBack moves a widget down the stack`() {
        showPanel()

        widget(clock).performCustomAccessibilityActionWithLabel(text(R.string.tools_move_down))

        assertThat(reordered).containsExactly(battery.id, clock.id, prayer.id).inOrder()
    }

    @Test
    fun `TalkBack opens a widget's menu`() {
        showPanel()

        widget(prayer).performCustomAccessibilityActionWithLabel(text(R.string.tools_options))

        assertThat(menu).isEqualTo(prayer)
    }

    @Test
    fun `swiping left sends Smart Tools away`() {
        showPanel()

        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()

        assertThat(closed).isEqualTo(1)
    }

    @Test
    fun `the search field opens NOOR's search`() {
        showPanel()

        compose.onNodeWithText(text(R.string.tools_search)).performClick()

        assertThat(searched).isEqualTo(1)
    }

    @Test
    fun `an empty Smart Tools offers to add a widget`() {
        state = state.copy(widgets = emptyList())
        showPanel()

        compose.onNodeWithText(text(R.string.tools_empty_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tools_add)).performClick()

        assertThat(added).isEqualTo(1)
    }

    @Test
    fun `the widget menu changes the size and asks before removing`() {
        var size: WidgetSize? = null
        var removeAsked = false
        var dismissed = false
        compose.setContent {
            Themed {
                WidgetMenuSheet(
                    title = label(prayer),
                    subtitle = null,
                    icon = NoorWidgetKind.PRAYER.icon,
                    islamic = true,
                    sizes = NoorWidgetKind.PRAYER.sizes,
                    current = WidgetSize.MEDIUM,
                    editing = false,
                    onResize = { size = it },
                    onSettings = null,
                    onOpenTasbih = null,
                    onEditTools = {},
                    onRemove = { removeAsked = true },
                    onDismiss = { dismissed = true },
                )
            }
        }

        compose.onNodeWithText(text(R.string.tools_size_large)).performClick()
        assertThat(size).isEqualTo(WidgetSize.LARGE)

        // No settings row for a widget that has none.
        assertThat(countOf(text(R.string.tools_widget_settings))).isEqualTo(0)
        compose.onNodeWithText(text(R.string.tools_remove)).performClick()
        assertThat(removeAsked).isTrue()
        assertThat(dismissed).isTrue()
    }

    private fun countOf(value: String): Int = compose.onAllNodesWithText(value).fetchSemanticsNodes().size

    private val weather = testWidgetProvider("sample.weather", "طقس اليوم", appLabel = "الطقس", columns = 4, rows = 2)
    private val forecast = testWidgetProvider("sample.weather", "توقعات الأسبوع", appLabel = "الطقس", columns = 4, rows = 4)
    private val music = testWidgetProvider("sample.music", "المشغّل", appLabel = "الموسيقى", columns = 4, rows = 1)

    private var addedNoor: Pair<NoorWidgetKind, WidgetSize>? = null
    private var addedApp: Pair<WidgetProvider, WidgetSize>? = null

    private fun showGallery() {
        val apps = listOf(
            GalleryApp("sample.music", 0, "الموسيقى", icon = null, providers = listOf(music)),
            GalleryApp("sample.weather", 0, "الطقس", icon = null, providers = listOf(weather, forecast)),
        )
        compose.setContent {
            Themed {
                WidgetGallery(
                    state = state,
                    frame = frameFor(408f),
                    host = FakeWidgetHost(),
                    loadApps = { apps },
                    loadPreview = { GalleryPreview.Nothing },
                    onAddNoor = { kind, size -> addedNoor = kind to size },
                    onAddApp = { provider, size -> addedApp = provider to size },
                    onDismiss = {},
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun `the gallery lists NOOR's widgets, then the apps that offer widgets`() {
        showGallery()

        compose.onNodeWithText(text(R.string.widget_prayer)).assertIsDisplayed()
        compose.onNodeWithText("الطقس").assertIsDisplayed()
        compose.onNodeWithText(context.resources.getQuantityString(R.plurals.gallery_widgets_count, 2, 2)).assertIsDisplayed()
    }

    @Test
    fun `searching the gallery narrows both lists`() {
        showGallery()

        compose.onNode(hasSetTextAction()).performTextInput("طقس")
        compose.waitForIdle()

        compose.onNodeWithText("الطقس").assertIsDisplayed()
        assertThat(countOf(text(R.string.widget_prayer))).isEqualTo(0)
        assertThat(countOf("الموسيقى")).isEqualTo(0)
    }

    @Test
    fun `a NOOR widget is added at the size shown`() {
        showGallery()

        compose.onNodeWithText(text(R.string.widget_battery)).performClick()
        compose.onNodeWithText(text(R.string.gallery_add)).performClick()

        assertThat(addedNoor).isEqualTo(NoorWidgetKind.BATTERY to WidgetSize.SMALL)
    }

    @Test
    fun `an app's widget is added at the size its app asks for`() {
        showGallery()

        compose.onNodeWithText("الموسيقى").performClick()
        compose.onNodeWithText(text(R.string.gallery_add)).performClick()

        // Four cells by one row: the slim strip.
        assertThat(addedApp).isEqualTo(music to WidgetSize.SLIM)
    }
}
