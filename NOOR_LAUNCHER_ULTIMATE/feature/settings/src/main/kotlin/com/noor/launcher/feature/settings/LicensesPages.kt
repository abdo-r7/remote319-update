package com.noor.launcher.feature.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import com.noor.launcher.core.designsystem.component.EmptyState
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What NOOR ships that others wrote, each with the licence text packaged in the APK. */
object SettingsLicenses {
    data class Entry(val file: String, @param:StringRes val title: Int, @param:StringRes val subtitle: Int)

    /** The APK's `assets/licenses` (the app's LicensesTest checks that every file is listed). */
    const val ASSET_DIR = "licenses"

    val entries: List<Entry> = listOf(
        Entry("Tanzil-Quran-Text-CC-BY-3.0.txt", R.string.license_tanzil, R.string.license_tanzil_sub),
        Entry("Hisn-al-Muslim-notice.txt", R.string.license_hisn, R.string.license_hisn_sub),
        Entry("Amiri-Quran-OFL-1.1.txt", R.string.license_amiri, R.string.license_amiri_sub),
        Entry("IBM-Plex-Sans-Arabic-OFL-1.1.txt", R.string.license_plex, R.string.license_plex_sub),
        Entry("Adhan-MIT.txt", R.string.license_adhan, R.string.license_adhan_sub),
    )

    fun byFile(file: String?): Entry = entries.firstOrNull { it.file == file } ?: entries.first()
}

@Composable
internal fun LicensesPage(onOpen: (file: String) -> Unit) = SettingsList {
    item {
        GlassGroup(Modifier.padding(top = NoorSpacing.sm)) {
            SettingsLicenses.entries.forEachIndexed { index, entry ->
                if (index > 0) GroupDivider()
                NavigationRow(
                    stringResource(entry.title),
                    subtitle = stringResource(entry.subtitle),
                    icon = NoorIcons.Document,
                    onClick = { onOpen(entry.file) },
                )
            }
        }
    }
}

/** A licence as the APK carries it: English, so laid out left to right in either language. */
@Composable
internal fun LicenseTextPage(file: String) {
    val context = LocalContext.current
    val text by produceState<String?>(null, file) {
        value = withContext(Dispatchers.IO) {
            runCatching { context.assets.open("${SettingsLicenses.ASSET_DIR}/$file").bufferedReader().use { it.readText() } }.getOrDefault("")
        }
    }
    SettingsList {
        item {
            val loaded = text
            when {
                loaded == null -> Unit
                loaded.isBlank() -> EmptyState(stringResource(R.string.license_unavailable), "", icon = NoorIcons.Document)
                else -> CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    SelectionContainer {
                        Text(
                            loaded.trim(),
                            style = Noor.type.bodySmall,
                            color = Noor.colors.textSecondary,
                            modifier = Modifier
                                .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm)
                                .fillMaxWidth()
                                .glass(Noor.colors, NoorShapes.large)
                                .padding(NoorSpacing.lg),
                        )
                    }
                }
            }
        }
    }
}
