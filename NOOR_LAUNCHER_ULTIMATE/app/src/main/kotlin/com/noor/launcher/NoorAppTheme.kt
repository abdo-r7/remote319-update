package com.noor.launcher

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.noor.launcher.core.data.apps.IconRepository
import com.noor.launcher.core.designsystem.theme.NoorTheme
import com.noor.launcher.core.model.NoorSettings
import com.noor.launcher.core.model.ThemeMode
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.LocalHapticsEnabled
import com.noor.launcher.core.ui.LocalIconRepository

/** Whether the NOOR theme is dark for these settings. */
@Composable
internal fun NoorSettings.isDarkTheme(): Boolean = when (appearance.themeMode) {
    ThemeMode.DARK -> true
    ThemeMode.LIGHT -> false
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
}

/**
 * App-wide theme: NOOR tokens from the user's settings plus the shared composition locals
 * (icon renderer, appearance, touch feedback). [reduceMotion] already includes Battery Saver and the system
 * "remove animations" setting. With haptics off in NOOR's settings, no NOOR screen vibrates: the
 * platform's haptic feedback is replaced by one that does nothing, so a switch, a wheel or a PIN pad
 * need not each remember to ask.
 */
@Composable
internal fun NoorAppTheme(
    settings: NoorSettings,
    icons: IconRepository,
    reduceMotion: Boolean,
    darkTheme: Boolean = settings.isDarkTheme(),
    content: @Composable () -> Unit,
) {
    val platformHaptics = LocalHapticFeedback.current
    CompositionLocalProvider(
        LocalIconRepository provides icons,
        LocalAppearance provides settings.appearance,
        LocalHapticsEnabled provides settings.gestures.haptics,
        LocalHapticFeedback provides if (settings.gestures.haptics) platformHaptics else NoHaptics,
    ) {
        NoorTheme(
            darkTheme = darkTheme,
            islamicAccent = settings.appearance.islamicAccent,
            reduceMotion = reduceMotion,
            content = content,
        )
    }
}

/** Haptic feedback for when the user has turned haptics off: every request is dropped. */
internal object NoHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}
