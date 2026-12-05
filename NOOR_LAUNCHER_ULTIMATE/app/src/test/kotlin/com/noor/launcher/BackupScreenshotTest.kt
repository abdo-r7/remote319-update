@file:OptIn(ExperimentalRoborazziApi::class)

package com.noor.launcher

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.noor.launcher.core.data.backup.BackupProblem
import com.noor.launcher.core.designsystem.component.NoorTopBar
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.testing.sampleBackupSummary
import com.noor.launcher.feature.settings.BackupContent
import com.noor.launcher.feature.settings.BackupStatus
import com.noor.launcher.feature.settings.BackupUiState
import com.noor.launcher.feature.settings.R as SettingsR
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId

/**
 * Backup and transfer: the page, a backup's preview before it replaces anything (its sheet opens in
 * a window of its own, so the whole screen is captured), and how a restore and a refusal end. The
 * counts are a sample backup's, not a real phone's.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "ar-rEG-w408dp-h907dp-xxhdpi")
class BackupScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    private val context: Context = RuntimeEnvironment.getApplication()

    private fun shot(name: String, state: BackupUiState) {
        compose.setContent {
            Themed {
                Column(Modifier.fillMaxSize().background(Noor.colors.background)) {
                    NoorTopBar(context.getString(SettingsR.string.settings_backup), onBack = {}, backLabel = context.getString(SettingsR.string.backup_preview_cancel))
                    BackupContent(state, onExport = {}, onImport = {}, onRestore = {}, onDismissPreview = {}, zone = ZoneId.of("Africa/Cairo"))
                }
            }
        }
        compose.waitForIdle()
        captureScreenRoboImage("src/test/screenshots/$name.png")
        compose.assertAccessible(name)
    }

    @Test
    fun backup_page() = shot("settings_backup_ar", BackupUiState())

    @Test
    fun backup_preview() = shot("settings_backup_preview_ar", BackupUiState(preview = sampleBackupSummary(missingApps = 2), numerals = NumeralStyle.EASTERN_ARABIC))

    @Test
    fun backup_restored() = shot("settings_backup_restored_ar", BackupUiState(status = BackupStatus.Imported(skippedApps = 2), numerals = NumeralStyle.EASTERN_ARABIC))

    @Test
    fun backup_refused() = shot("settings_backup_refused_ar", BackupUiState(status = BackupStatus.Failed(BackupProblem.NEWER_VERSION)))

    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun backup_saved_en() = shot("settings_backup_saved_en", BackupUiState(status = BackupStatus.Exported))

    @Test
    @Config(qualifiers = "en-rUS-w408dp-h907dp-xxhdpi")
    fun backup_preview_en() = shot("settings_backup_preview_en", BackupUiState(preview = sampleBackupSummary(missingApps = 1)))
}
