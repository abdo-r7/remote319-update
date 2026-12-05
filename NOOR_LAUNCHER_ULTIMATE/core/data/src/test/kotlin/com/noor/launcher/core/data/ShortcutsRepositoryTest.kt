package com.noor.launcher.core.data

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.noor.launcher.core.data.ShadowPublishedShortcuts.Companion.published
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.LauncherShortcutsRepository
import com.noor.launcher.core.data.apps.ShortcutsRepository
import com.noor.launcher.core.model.LauncherApp
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.model.AppShortcut
import com.noor.launcher.core.model.LockSettings
import com.noor.launcher.core.testing.FakeAppLock
import com.noor.launcher.core.testing.FakeAppsRepository
import com.noor.launcher.core.testing.testApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], shadows = [ShadowPublishedShortcuts::class])
class ShortcutsRepositoryTest {
    private val context: Application = ApplicationProvider.getApplicationContext()
    private val launcherApps: ShadowPublishedShortcuts = Shadow.extract(context.getSystemService(LauncherApps::class.java))
    private val chat = testApp("com.chat", "Chat")
    private val camera = testApp("com.camera", "Camera")
    private val lock = FakeAppLock()

    // The fake knows no user handles; these tests run as the phone's main user.
    private val apps: AppsRepository = object : AppsRepository by FakeAppsRepository(listOf(chat, camera)) {
        override fun userHandle(serial: Long) = Process.myUserHandle().takeIf { serial == 0L }
    }

    // The builder takes the package from the context; the system sets the publishing app's.
    private fun shortcut(app: LauncherApp, id: String, label: String, rank: Int = 0): ShortcutInfo =
        ShortcutInfo.Builder(context, id)
            .setShortLabel(label)
            .setActivity(ComponentName(app.packageName, app.key.className))
            .setIntent(Intent(Intent.ACTION_VIEW))
            .setRank(rank)
            .build()
            .also { ReflectionHelpers.setField(it, "mPackageName", app.packageName) }

    private fun add(info: ShortcutInfo, manifest: Boolean = false, enabled: Boolean = true) =
        launcherApps.addDynamicShortcut(published(info, manifest, enabled))

    private fun repository() = LauncherShortcutsRepository(context, apps, lock, Dispatchers.Unconfined)

    @Test
    fun `nothing is read while NOOR is not the default home app`() = runTest {
        launcherApps.setHasShortcutHostPermission(false)
        add(shortcut(chat, "new", "New chat"))
        val repo = repository()
        assertThat(repo.isAvailable()).isFalse()
        assertThat(repo.all()).isEmpty()
        assertThat(repo.shortcutsFor(chat.key)).isEmpty()
    }

    @Test
    fun `the app's own shortcuts come first, then its dynamic ones by rank, and disabled ones never`() = runTest {
        launcherApps.setHasShortcutHostPermission(true)
        add(shortcut(chat, "recent", "Recent: Sara", rank = 1))
        add(shortcut(chat, "pinned-friend", "Recent: Omar", rank = 0))
        add(shortcut(chat, "new", "New chat", rank = 3), manifest = true)
        add(shortcut(chat, "broken", "Old feature"), manifest = true, enabled = false)
        val all = repository().all()
        assertThat(all.map { it.shortLabel }).containsExactly("New chat", "Recent: Omar", "Recent: Sara").inOrder()
        assertThat(all.map { it.packageName to it.activity }.distinct()).containsExactly(chat.packageName to chat.key.className)
        assertThat(all.map { it.userSerial }.distinct()).containsExactly(0L)
    }

    @Test
    fun `an app's menu lists only that app's shortcuts, four at most`() = runTest {
        launcherApps.setHasShortcutHostPermission(true)
        add(shortcut(camera, "selfie", "Selfie"), manifest = true)
        (1..6).forEach { add(shortcut(chat, "c$it", "Chat $it", rank = it)) }
        val forChat = repository().shortcutsFor(chat.key)
        assertThat(forChat).hasSize(ShortcutsRepository.MAX_PER_APP)
        assertThat(forChat.map { it.shortLabel }).containsExactly("Chat 1", "Chat 2", "Chat 3", "Chat 4").inOrder()
        assertThat(repository().shortcutsFor(camera.key).map { it.shortLabel }).containsExactly("Selfie")
    }

    @Test
    fun `a shortcut of a locked app opens NOOR's lock screen, not the app`() = runTest {
        lock.update { LockSettings(lockedApps = setOf(chat.packageName)) }
        val shortcut = AppShortcut(chat.packageName, "new", 0, chat.key.className, "New chat", null)
        assertThat(repository().launch(shortcut)).isTrue()
        val started = shadowOf(context).nextStartedActivity
        assertThat(started.component?.className).isEqualTo(NoorScreens.UNLOCK_ACTIVITY)
        assertThat(started.getStringExtra(NoorScreens.EXTRA_UNLOCK_SHORTCUT_ID)).isEqualTo("new")
        assertThat(started.getStringExtra(NoorScreens.EXTRA_UNLOCK_SHORTCUT_PACKAGE)).isEqualTo(chat.packageName)
    }
}
