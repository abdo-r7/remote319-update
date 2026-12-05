package com.noor.launcher.security

import android.content.Intent
import android.graphics.Color
import android.graphics.Rect
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.NoorAppTheme
import com.noor.launcher.core.common.device.DeviceConditions
import com.noor.launcher.core.data.apps.AppsRepository
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.data.apps.ShortcutsRepository
import com.noor.launcher.core.data.security.AppLock
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.data.system.AppActions
import com.noor.launcher.core.data.system.NoorScreens
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.model.AppKey
import com.noor.launcher.core.model.AppShortcut
import com.noor.launcher.core.model.LockTarget
import com.noor.launcher.core.ui.AppIcon
import com.noor.launcher.feature.privacy.R
import com.noor.launcher.feature.privacy.openScreenLockSettings
import com.noor.launcher.feature.privacy.unlock.LockBadge
import com.noor.launcher.feature.privacy.unlock.UnlockRoute
import com.noor.launcher.isDarkTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** What the lock screen opens once unlocked: an app, one of its shortcuts, or something in it. */
internal sealed interface UnlockRequest {
    val packageName: String
    val userSerial: Long
    val bounds: Rect?

    data class App(val key: AppKey, override val bounds: Rect?) : UnlockRequest {
        override val packageName: String get() = key.packageName
        override val userSerial: Long get() = key.userSerial
    }

    data class Shortcut(
        override val packageName: String,
        val id: String,
        override val userSerial: Long,
        override val bounds: Rect?,
    ) : UnlockRequest

    /** A contact, a file or a page that opens in [packageName], a locked app. */
    data class Content(val target: Intent, override val packageName: String) : UnlockRequest {
        override val userSerial: Long get() = 0L
        override val bounds: Rect? get() = null
    }

    companion object {
        fun from(intent: Intent?): UnlockRequest? {
            intent ?: return null
            IntentCompat.getParcelableExtra(intent, NoorScreens.EXTRA_UNLOCK_INTENT, Intent::class.java)?.let { target ->
                val pkg = intent.getStringExtra(NoorScreens.EXTRA_UNLOCK_INTENT_PACKAGE) ?: return null
                return Content(target, pkg)
            }
            val bounds = IntentCompat.getParcelableExtra(intent, NoorScreens.EXTRA_UNLOCK_BOUNDS, Rect::class.java)
            AppKey.unflatten(intent.getStringExtra(NoorScreens.EXTRA_UNLOCK_APP))?.let { return App(it, bounds) }
            val pkg = intent.getStringExtra(NoorScreens.EXTRA_UNLOCK_SHORTCUT_PACKAGE) ?: return null
            val id = intent.getStringExtra(NoorScreens.EXTRA_UNLOCK_SHORTCUT_ID) ?: return null
            return Shortcut(pkg, id, intent.getLongExtra(NoorScreens.EXTRA_UNLOCK_SHORTCUT_USER, 0L), bounds)
        }
    }
}

/**
 * NOOR's lock screen for an app opened from NOOR: Android's fingerprint (or phone lock) prompt,
 * or NOOR's PIN pad, then the app. In a task of its own that Recents doesn't list, and never in a
 * screenshot. Leaving it (Home, Back, Cancel) leaves the app locked.
 */
@AndroidEntryPoint
class UnlockActivity : ComponentActivity() {

    @Inject lateinit var icons: IconRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var deviceConditions: DeviceConditions
    @Inject lateinit var apps: AppsRepository
    @Inject lateinit var appActions: AppActions
    @Inject lateinit var shortcuts: ShortcutsRepository
    @Inject lateinit var lock: AppLock

    private var request by mutableStateOf<UnlockRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        request = UnlockRequest.from(intent)
        if (request == null) {
            finish()
            return
        }
        setContent {
            val settings by remember { settingsRepository.settings }.collectAsStateWithLifecycle(initialValue = null)
            val powerSave by remember { deviceConditions.powerSaveMode }.collectAsStateWithLifecycle(initialValue = false)
            val current = settings ?: return@setContent
            val asked = request ?: return@setContent
            val reduceMotion = current.performance.reduceMotion || powerSave || deviceConditions.systemAnimationsDisabled()
            val dark = current.isDarkTheme()
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            NoorAppTheme(current, icons, reduceMotion, darkTheme = dark) {
                val label = remember(asked) { labelOf(asked) }
                val iconKey = remember(asked) { iconOf(asked) }
                Box(Modifier.fillMaxSize().background(Noor.colors.background).windowInsetsPadding(WindowInsets.safeDrawing)) {
                    UnlockRoute(
                        target = LockTarget.App(asked.packageName),
                        title = label,
                        promptTitle = getString(R.string.unlock_prompt_title, label),
                        header = { if (iconKey != null) AppIcon(iconKey, 72.dp) else LockBadge() },
                        onOpen = { open(asked) },
                        onSetScreenLock = { openScreenLockSettings(this@UnlockActivity) },
                        onCancel = ::finishAndRemoveTask,
                        onOpenAnyway = {
                            // Nothing can be checked (no screen lock, no PIN): the owner's choice.
                            lock.unlocked(LockTarget.App(asked.packageName))
                            open(asked)
                        },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        UnlockRequest.from(intent)?.let { request = it }
    }

    /** Home, or another app: the lock screen goes, and the app stays locked. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        finishAndRemoveTask()
    }

    private fun open(asked: UnlockRequest) {
        when (asked) {
            is UnlockRequest.App -> appActions.launch(asked.key, asked.bounds)
            is UnlockRequest.Shortcut -> shortcuts.launch(
                AppShortcut(asked.packageName, asked.id, asked.userSerial, activity = null, shortLabel = "", longLabel = null),
                asked.bounds,
            )
            is UnlockRequest.Content -> appActions.open(asked.target)
        }
        finishAndRemoveTask()
    }

    /** The app's name as NOOR shows it, else as Android does, else its package. */
    private fun labelOf(asked: UnlockRequest): String {
        val app = apps.catalog.value.apps.firstOrNull { it.packageName == asked.packageName && it.key.userSerial == asked.userSerial }
            ?: apps.catalog.value.apps.firstOrNull { it.packageName == asked.packageName }
        if (app != null) return app.label
        return runCatching {
            @Suppress("DEPRECATION")
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(asked.packageName, 0)).toString()
        }.getOrDefault(asked.packageName)
    }

    private fun iconOf(asked: UnlockRequest): AppKey? = when (asked) {
        is UnlockRequest.App -> asked.key
        is UnlockRequest.Shortcut ->
            apps.catalog.value.apps.firstOrNull { it.packageName == asked.packageName && it.key.userSerial == asked.userSerial }?.key
        is UnlockRequest.Content -> apps.catalog.value.apps.firstOrNull { it.packageName == asked.packageName }?.key
    }
}
