package com.noor.launcher.feature.settings

import android.app.Application
import android.provider.DocumentsContract
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.location.LocationRepository
import com.noor.launcher.core.data.performance.StartKind
import com.noor.launcher.core.data.performance.StartupRecord
import com.noor.launcher.core.data.performance.StartupSummary
import com.noor.launcher.core.model.GestureAction
import com.noor.launcher.core.model.HomeGesture
import com.noor.launcher.core.model.LocationSource
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.PrayerMethod
import com.noor.launcher.core.model.ThemeMode
import com.noor.launcher.core.search.contacts.Contact
import com.noor.launcher.core.search.contacts.ContactsDirectory
import com.noor.launcher.core.search.files.SearchFolder
import com.noor.launcher.core.search.files.SearchFolders
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.FakeDefaultHomeManager
import com.noor.launcher.core.testing.FakeGestureService
import com.noor.launcher.core.testing.FakeHiddenAppsRepository
import com.noor.launcher.core.testing.FakeSettingsRepository
import com.noor.launcher.core.testing.FakeStartupHistory
import com.noor.launcher.core.testing.MainDispatcherRule
import com.noor.launcher.core.testing.awaitUntil
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsViewModelTest {
    @get:Rule val main = MainDispatcherRule()

    private val settings = FakeSettingsRepository()
    private val quran = testApp("com.quran", "القرآن")
    private val apps = FakeAppsRepository(listOf(quran))
    private val hidden = FakeHiddenAppsRepository()
    private val contacts = FakeContacts()
    private val gestureService = FakeGestureService()
    private val startupHistory = FakeStartupHistory()
    private val context: Application = ApplicationProvider.getApplicationContext()

    private class FakeContacts(var allowed: Boolean = false) : ContactsDirectory {
        override fun canRead() = allowed
        override suspend fun contacts(): List<Contact> = emptyList()
        override fun forget() = Unit
    }

    private fun viewModel() = SettingsViewModel(
        settingsRepository = settings,
        locationRepository = LocationRepository(context, Dispatchers.Unconfined),
        apps = apps,
        hidden = hidden,
        defaultHome = FakeDefaultHomeManager(isDefault = true),
        contactsDirectory = contacts,
        searchFolders = SearchFolders(context, Dispatchers.Unconfined),
        gestureService = gestureService,
        startupHistory = startupHistory,
        io = Dispatchers.Unconfined,
    )

    @Test
    fun `each gesture keeps the action chosen for it, an app included`() = runTest {
        val vm = viewModel()
        vm.setGestureAction(HomeGesture.DOUBLE_TAP, GestureAction.LockScreen)
        vm.setGestureAction(HomeGesture.EDGE_SWIPE_LEFT, GestureAction.LaunchApp(quran.key))
        vm.uiState.test {
            val gestures = awaitUntil { it.settings.gestures.edgeSwipeLeft is GestureAction.LaunchApp }.settings.gestures
            assertThat(gestures.doubleTap).isEqualTo(GestureAction.LockScreen)
            assertThat(gestures.edgeSwipeLeft).isEqualTo(GestureAction.LaunchApp(quran.key))
            assertThat(gestures.swipeUp).isEqualTo(GestureAction.OpenAppLibrary)
            cancelAndIgnoreRemainingEvents()
        }
        assertThat(settings.settings.first().gestures.doubleTap).isEqualTo(GestureAction.LockScreen)
    }

    @Test
    fun `the performance page shows Android's latest record of NOOR's starts, read again each time it opens`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            // Not read yet: the page shows no measured section rather than an empty one.
            assertThat(awaitUntil { it.apps.isNotEmpty() }.startups).isNull()
            vm.refreshSystemState()
            assertThat(awaitUntil { it.startups != null }.startups?.measured).isFalse()

            val cold = StartupRecord(StartKind.COLD, firstFrameMillis = 480, fullyDrawnMillis = 720)
            startupHistory.current = StartupSummary(supported = true, cold = cold)
            vm.refreshSystemState() // The page opened again.
            assertThat(awaitUntil { it.startups?.cold != null }.startups?.cold).isEqualTo(cold)
            assertThat(startupHistory.reads).isEqualTo(2)

            // An older Android keeps no records, which the page says instead of a number.
            startupHistory.current = StartupSummary(supported = false)
            vm.refreshSystemState()
            assertThat(awaitUntil { it.startups?.supported == false }.startups?.measured).isFalse()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the gesture service shows as on or off, and NOOR can turn it off`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            assertThat(awaitUntil { it.apps.isNotEmpty() }.gestureServiceOn).isFalse()
            gestureService.on = true
            awaitUntil { it.gestureServiceOn }
            vm.settingsEvents.test {
                vm.turnOffGestureService()
                assertThat(awaitItem()).isEqualTo(SettingsEvent.GestureServiceOff)
                // Already off: nothing to turn off, nothing to say.
                vm.turnOffGestureService()
                expectNoEvents()
            }
            awaitUntil { !it.gestureServiceOn }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `contacts search turns on only with the permission, which the user can also give later`() = runTest {
        val vm = viewModel()
        vm.settingsEvents.test {
            // The user declined the system dialog: the switch stays off and they are told why.
            vm.setContactsSearch(true)
            assertThat(awaitItem()).isEqualTo(SettingsEvent.ContactsPermissionDenied)
        }
        assertThat(settings.current.search.contacts).isFalse()

        vm.uiState.test {
            assertThat(awaitItem().contactsAllowed).isFalse()
            contacts.allowed = true // Allowed later, from the system's app settings.
            vm.refreshSystemState()
            assertThat(awaitUntil { it.contactsAllowed }.settings.search.contacts).isFalse()
            vm.setContactsSearch(true)
            assertThat(awaitUntil { it.settings.search.contacts }.contactsAllowed).isTrue()
            vm.setContactsSearch(false)
            awaitUntil { !it.settings.search.contacts }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a picked folder is kept for search, and removing it gives the access back`() = runTest {
        val vm = viewModel()
        val tree = DocumentsContract.buildTreeDocumentUri("com.android.externalstorage.documents", "primary:Documents/Work")
        vm.uiState.test {
            vm.addSearchFolder(tree)
            val added = awaitUntil { it.searchFolders.isNotEmpty() }
            assertThat(added.settings.search.files).isTrue()
            assertThat(added.settings.search.fileFolders).containsExactly(tree.toString())
            // The folder's app is not running in the test, so the name comes from its path.
            assertThat(added.searchFolders).containsExactly(SearchFolder(tree.toString(), "Work", readable = true))
            assertThat(context.contentResolver.persistedUriPermissions.map { it.uri }).containsExactly(tree)

            vm.addSearchFolder(tree) // Picking it again does not list it twice.
            vm.removeSearchFolder(added.searchFolders.single())
            assertThat(awaitUntil { it.searchFolders.isEmpty() }.settings.search.fileFolders).isEmpty()
            cancelAndIgnoreRemainingEvents()
        }
        assertThat(context.contentResolver.persistedUriPermissions).isEmpty()
    }

    @Test
    fun `manual coordinates typed in Arabic digits are saved`() = runTest {
        val vm = viewModel()
        vm.settingsEvents.test {
            vm.saveManual("مكة", "٢١٫٤٢٢٥", "39.8262", "Asia/Riyadh")
            assertThat(awaitItem()).isEqualTo(SettingsEvent.LocationSaved("مكة"))
        }
        val location = settings.current.prayer.location!!
        assertThat(location.latitude).isWithin(1e-9).of(21.4225)
        assertThat(location.longitude).isWithin(1e-9).of(39.8262)
        assertThat(location.zoneId).isEqualTo("Asia/Riyadh")
        assertThat(location.source).isEqualTo(LocationSource.MANUAL)
    }

    @Test
    fun `out of range or unknown zone is refused and nothing is saved`() = runTest {
        val vm = viewModel()
        vm.settingsEvents.test {
            vm.saveManual("x", "91", "10", "Asia/Riyadh")
            assertThat(awaitItem()).isEqualTo(SettingsEvent.InvalidInput)
            vm.saveManual("x", "10", "10", "Mars/Olympus")
            assertThat(awaitItem()).isEqualTo(SettingsEvent.InvalidInput)
        }
        assertThat(settings.current.prayer.location).isNull()
    }

    @Test
    fun `cities are searchable and choosing one sets the location and recommends a method`() = runTest {
        val vm = viewModel()
        vm.uiState.test {
            vm.loadCities(Locale.ENGLISH)
            vm.onCityQuery("cairo")
            val state = awaitUntil { it.cityQuery == "cairo" && it.cities.isNotEmpty() }
            val cairo = state.cities.first { it.zoneId == "Africa/Cairo" }
            vm.chooseCity(cairo)
            val saved = awaitUntil { it.settings.prayer.location != null }
            assertThat(saved.settings.prayer.location!!.source).isEqualTo(LocationSource.CITY_LIST)
            assertThat(saved.recommendedMethod).isEqualTo(PrayerMethod.EGYPTIAN)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `settings changes are persisted through the repository`() = runTest {
        val vm = viewModel()
        vm.update { it.copy(appearance = it.appearance.copy(themeMode = ThemeMode.LIGHT)) }
        assertThat(settings.current.appearance.themeMode).isEqualTo(ThemeMode.LIGHT)
        assertThat(settings.current).isNotEqualTo(NoorSettings())
    }
}
