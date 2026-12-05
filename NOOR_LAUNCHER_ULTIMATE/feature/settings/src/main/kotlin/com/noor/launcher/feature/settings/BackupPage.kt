package com.noor.launcher.feature.settings

import android.content.ActivityNotFoundException
import android.database.SQLException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.noor.launcher.core.data.backup.BackupPreview
import com.noor.launcher.core.data.backup.BackupProblem
import com.noor.launcher.core.data.backup.BackupRead
import com.noor.launcher.core.data.backup.BackupRepository
import com.noor.launcher.core.data.backup.BackupSummary
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NavigationRow
import com.noor.launcher.core.designsystem.component.NoorDangerButton
import com.noor.launcher.core.designsystem.component.NoorSecondaryButton
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.ui.NoorBottomSheet
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.use24HourClock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject

/** What the backup page is doing: one thing at a time. */
enum class BackupWork { EXPORTING, READING, IMPORTING }

/** How the last thing done on the page ended, shown at its top until the next. */
sealed interface BackupStatus {
    data object Exported : BackupStatus
    data class Imported(val skippedApps: Int) : BackupStatus
    data class Failed(val problem: BackupProblem) : BackupStatus

    /** Android could not store the backup: nothing was changed. */
    data object ImportFailed : BackupStatus

    /** The phone has no app to pick or create a document with. */
    data object NoFilePicker : BackupStatus
}

@Immutable
data class BackupUiState(
    val work: BackupWork? = null,
    /** The backup the user picked, counted, until they restore it or cancel. */
    val preview: BackupSummary? = null,
    val status: BackupStatus? = null,
    val numerals: NumeralStyle = NumeralStyle.WESTERN,
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val backups: BackupRepository,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    private val work = MutableStateFlow<BackupWork?>(null)
    private val pending = MutableStateFlow<BackupPreview?>(null)
    private val status = MutableStateFlow<BackupStatus?>(null)

    val uiState: StateFlow<BackupUiState> = combine(work, pending, status, settingsRepository.settings) { w, p, s, settings ->
        BackupUiState(work = w, preview = p?.summary, status = s, numerals = settings.appearance.numerals)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BackupUiState())

    fun suggestedFileName(): String = backups.suggestedFileName()

    /** Writes a backup to the document the user just created. */
    fun export(uri: Uri) = start(BackupWork.EXPORTING) {
        status.value = backups.exportTo(uri)?.let(BackupStatus::Failed) ?: BackupStatus.Exported
    }

    /** Reads the picked file and shows what it holds; nothing changes until [restore]. */
    fun read(uri: Uri) = start(BackupWork.READING) {
        when (val read = backups.readFrom(uri)) {
            is BackupRead.Ready -> {
                status.value = null
                pending.value = read.preview
            }
            is BackupRead.Failed -> status.value = BackupStatus.Failed(read.problem)
        }
    }

    fun dismissPreview() {
        pending.value = null
    }

    /** Puts the previewed backup in place. */
    fun restore() {
        val preview = pending.value ?: return
        start(BackupWork.IMPORTING) {
            pending.value = null
            status.value = try {
                // Finished even if the page closes meanwhile: an import is one change, done or not begun.
                val result = withContext(NonCancellable) { backups.import(preview) }
                BackupStatus.Imported(result.skippedApps)
            } catch (e: IOException) {
                BackupStatus.ImportFailed
            } catch (e: SQLException) {
                BackupStatus.ImportFailed
            }
        }
    }

    fun noFilePicker() {
        status.value = BackupStatus.NoFilePicker
    }

    private fun start(kind: BackupWork, block: suspend () -> Unit) {
        if (work.value != null) return
        work.value = kind
        viewModelScope.launch {
            try {
                block()
            } finally {
                work.value = null
            }
        }
    }
}

/** File types a backup can come as: document providers name a `.json` file in more than one way. */
private val BACKUP_TYPES = arrayOf(BackupRepository.MIME_TYPE, "text/*", "application/octet-stream")

/**
 * Backup and transfer: NOOR's settings, home screen and Islamic progress in one file the user keeps
 * where they choose, with Android's document picker (no storage permission). A backup is read and
 * shown before it replaces anything.
 */
@Composable
fun BackupPage(viewModel: BackupViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BackupRepository.MIME_TYPE)) { uri ->
        uri?.let(viewModel::export)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(viewModel::read) }
    BackupContent(
        state = state,
        onExport = {
            if (state.work == null) {
                try {
                    create.launch(viewModel.suggestedFileName())
                } catch (e: ActivityNotFoundException) {
                    viewModel.noFilePicker()
                }
            }
        },
        onImport = {
            if (state.work == null) {
                try {
                    open.launch(BACKUP_TYPES)
                } catch (e: ActivityNotFoundException) {
                    viewModel.noFilePicker()
                }
            }
        },
        onRestore = viewModel::restore,
        onDismissPreview = viewModel::dismissPreview,
    )
}

/** The backup page itself, from [state]; [zone] is where the backup's time is shown. */
@Composable
fun BackupContent(
    state: BackupUiState,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onRestore: () -> Unit,
    onDismissPreview: () -> Unit,
    zone: ZoneId = ZoneId.systemDefault(),
) {
    SettingsList {
        item { BackupHero() }
        state.status?.let { status -> item { StatusCard(status, state.numerals) } }
        item {
            GlassGroup(Modifier.padding(top = NoorSpacing.md)) {
                NavigationRow(
                    stringResource(R.string.backup_export),
                    subtitle = stringResource(R.string.backup_export_sub),
                    icon = NoorIcons.Document,
                    value = if (state.work == BackupWork.EXPORTING) stringResource(R.string.backup_busy_export) else null,
                    onClick = onExport,
                )
                GroupDivider()
                NavigationRow(
                    stringResource(R.string.backup_import),
                    subtitle = stringResource(R.string.backup_import_sub),
                    icon = NoorIcons.Refresh,
                    iconTint = Noor.colors.islamic,
                    value = when (state.work) {
                        BackupWork.READING -> stringResource(R.string.backup_busy_read)
                        BackupWork.IMPORTING -> stringResource(R.string.backup_busy_import)
                        else -> null
                    },
                    onClick = onImport,
                )
            }
        }
        item { SectionHeader(stringResource(R.string.backup_carried)) }
        item {
            GlassGroup {
                FactRow(NoorIcons.Settings, Noor.colors.accentGlow, stringResource(R.string.backup_carried_settings), stringResource(R.string.backup_carried_settings_sub))
                GroupDivider()
                FactRow(NoorIcons.Pages, Noor.colors.accentGlow, stringResource(R.string.backup_carried_home))
                GroupDivider()
                FactRow(NoorIcons.Widgets, Noor.colors.accentGlow, stringResource(R.string.backup_carried_widgets))
                GroupDivider()
                FactRow(NoorIcons.Quran, Noor.colors.islamic, stringResource(R.string.backup_carried_quran))
                GroupDivider()
                FactRow(NoorIcons.Tasbih, Noor.colors.islamic, stringResource(R.string.backup_carried_tasbih))
                GroupDivider()
                FactRow(NoorIcons.Checklist, Noor.colors.accentGlow, stringResource(R.string.backup_carried_tasks))
                GroupDivider()
                FactRow(NoorIcons.Apps, Noor.colors.accentGlow, stringResource(R.string.backup_carried_categories))
            }
        }
        item { SectionHeader(stringResource(R.string.backup_not_carried)) }
        item {
            GlassGroup {
                FactRow(NoorIcons.Lock, Noor.colors.islamic, stringResource(R.string.backup_not_carried_body), emphasis = false)
            }
        }
        item {
            Text(
                stringResource(R.string.backup_note),
                style = Noor.type.caption,
                color = Noor.colors.textTertiary,
                modifier = Modifier.padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.md),
            )
        }
    }
    state.preview?.let { summary ->
        BackupPreviewSheet(
            summary = summary,
            numerals = state.numerals,
            work = state.work,
            savedCurrent = state.status == BackupStatus.Exported,
            zone = zone,
            onSaveCurrent = onExport,
            onRestore = onRestore,
            onDismiss = onDismissPreview,
        )
    }
}

/** The promise at the top: one file, kept where the user chooses. */
@Composable
private fun BackupHero() {
    Column(
        Modifier
            .padding(horizontal = NoorSpacing.lg)
            .padding(top = NoorSpacing.sm)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.extraLarge, islamicTint = true)
            .padding(horizontal = NoorSpacing.xl, vertical = NoorSpacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp).clip(NoorShapes.pill).background(Noor.colors.accentGlow.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(NoorIcons.Document, contentDescription = null, tint = Noor.colors.accentGlow, modifier = Modifier.size(32.dp))
        }
        Spacer(Modifier.height(NoorSpacing.md))
        Text(
            stringResource(R.string.backup_hero_title),
            style = Noor.type.title,
            color = Noor.colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(NoorSpacing.xs))
        Text(stringResource(R.string.backup_hero_body), style = Noor.type.bodySmall, color = Noor.colors.textSecondary, textAlign = TextAlign.Center)
    }
}

@Composable
private fun StatusCard(status: BackupStatus, numerals: NumeralStyle) {
    val good = status is BackupStatus.Exported || status is BackupStatus.Imported
    val title = when (status) {
        BackupStatus.Exported -> stringResource(R.string.backup_done_export)
        is BackupStatus.Imported -> stringResource(R.string.backup_done_import)
        is BackupStatus.Failed -> stringResource(
            if (status.problem == BackupProblem.UNWRITABLE) R.string.backup_problem_export_title else R.string.backup_problem_title,
        )
        BackupStatus.ImportFailed, BackupStatus.NoFilePicker -> stringResource(R.string.backup_problem_title)
    }
    val detail = when (status) {
        BackupStatus.Exported -> stringResource(R.string.backup_done_export_sub)
        is BackupStatus.Imported -> if (status.skippedApps == 0) {
            stringResource(R.string.backup_done_import_all)
        } else {
            pluralStringResource(R.plurals.backup_skipped_apps, status.skippedApps, NoorFormat.number(status.skippedApps.toLong(), numerals))
        }
        is BackupStatus.Failed -> stringResource(status.problem.messageRes())
        BackupStatus.ImportFailed -> stringResource(R.string.backup_problem_import)
        BackupStatus.NoFilePicker -> stringResource(R.string.backup_problem_no_picker)
    }
    GlassGroup(Modifier.padding(top = NoorSpacing.md)) {
        FactRow(
            icon = if (good) NoorIcons.Check else NoorIcons.Info,
            tint = if (good) Noor.colors.islamic else Noor.colors.danger,
            title = title,
            subtitle = detail,
        )
    }
}

private fun BackupProblem.messageRes(): Int = when (this) {
    BackupProblem.NOT_A_BACKUP -> R.string.backup_problem_not_backup
    BackupProblem.NEWER_VERSION -> R.string.backup_problem_newer
    BackupProblem.DAMAGED -> R.string.backup_problem_damaged
    BackupProblem.TOO_LARGE -> R.string.backup_problem_too_large
    BackupProblem.UNREADABLE -> R.string.backup_problem_unreadable
    BackupProblem.UNWRITABLE -> R.string.backup_problem_unwritable
}

/** A fact, not an action: an icon badge, a title, and a line under it. */
@Composable
private fun FactRow(icon: ImageVector, tint: Color, title: String, subtitle: String? = null, emphasis: Boolean = true) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(NoorShapes.small).background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.width(NoorSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = if (emphasis) Noor.type.body else Noor.type.bodySmall,
                color = if (emphasis) Noor.colors.textPrimary else Noor.colors.textSecondary,
            )
            if (subtitle != null) Text(subtitle, style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
        }
    }
}

/** What the picked backup holds, and what restoring it replaces, before the user agrees. */
@Composable
private fun BackupPreviewSheet(
    summary: BackupSummary,
    numerals: NumeralStyle,
    work: BackupWork?,
    savedCurrent: Boolean,
    zone: ZoneId,
    onSaveCurrent: () -> Unit,
    onRestore: () -> Unit,
    onDismiss: () -> Unit,
) {
    NoorBottomSheet(onDismiss = onDismiss) {
        // What it holds scrolls; the choice stays in reach under it, as on iOS.
        Column {
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(NoorSpacing.md),
            ) {
                Column(Modifier.padding(horizontal = NoorSpacing.xl)) {
                    Text(
                        stringResource(R.string.backup_preview_title),
                        style = Noor.type.title,
                        color = Noor.colors.textPrimary,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(Modifier.height(NoorSpacing.xs))
                    Text(madeLine(summary, numerals, zone), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
                }
                GlassGroup {
                    fun count(value: Int): String? = if (value == 0) null else NoorFormat.number(value.toLong(), numerals)
                    SummaryRow(stringResource(R.string.backup_preview_settings), count(summary.settings))
                    GroupDivider()
                    SummaryRow(stringResource(R.string.backup_preview_pages), count(summary.pages))
                    GroupDivider()
                    SummaryRow(stringResource(R.string.backup_preview_apps), count(summary.apps))
                    GroupDivider()
                    SummaryRow(stringResource(R.string.backup_preview_folders), count(summary.folders))
                    GroupDivider()
                    SummaryRow(stringResource(R.string.backup_preview_widgets), count(summary.widgets))
                    GroupDivider()
                    SummaryRow(
                        stringResource(R.string.backup_preview_quran),
                        if (summary.hasQuranPosition) stringResource(R.string.backup_preview_quran_saved) else null,
                    )
                    GroupDivider()
                    SummaryRow(stringResource(R.string.backup_preview_bookmarks), count(summary.bookmarks))
                    GroupDivider()
                    SummaryRow(stringResource(R.string.backup_preview_tasbih), count(summary.tasbih))
                    GroupDivider()
                    SummaryRow(stringResource(R.string.backup_preview_tasks), count(summary.tasks))
                    GroupDivider()
                    SummaryRow(stringResource(R.string.backup_preview_categories), count(summary.categories))
                }
                if (summary.missingApps > 0) {
                    GlassGroup {
                        FactRow(
                            NoorIcons.Info,
                            Noor.colors.accentGlow,
                            pluralStringResource(R.plurals.backup_skipped_apps, summary.missingApps, NoorFormat.number(summary.missingApps.toLong(), numerals)),
                            emphasis = false,
                        )
                    }
                }
                Text(
                    stringResource(R.string.backup_preview_replaces),
                    style = Noor.type.bodySmall,
                    color = Noor.colors.textSecondary,
                    modifier = Modifier.padding(horizontal = NoorSpacing.xl),
                )
            }
            Column(
                Modifier.fillMaxWidth().padding(horizontal = NoorSpacing.xl).padding(top = NoorSpacing.md, bottom = NoorSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(NoorSpacing.sm),
            ) {
                if (savedCurrent) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                        Icon(NoorIcons.Check, contentDescription = null, tint = Noor.colors.islamic, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(NoorSpacing.sm))
                        Text(stringResource(R.string.backup_done_export), style = Noor.type.body, color = Noor.colors.textPrimary)
                    }
                } else {
                    NoorSecondaryButton(
                        if (work == BackupWork.EXPORTING) stringResource(R.string.backup_busy_export) else stringResource(R.string.backup_preview_save_current),
                        onClick = onSaveCurrent,
                        icon = NoorIcons.Document,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(NoorSpacing.sm)) {
                    NoorSecondaryButton(stringResource(R.string.backup_preview_cancel), onClick = onDismiss, modifier = Modifier.weight(1f))
                    NoorDangerButton(
                        stringResource(R.string.backup_preview_restore),
                        onClick = onRestore,
                        enabled = work == null,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun madeLine(summary: BackupSummary, numerals: NumeralStyle, zone: ZoneId): String {
    val version = summary.appVersion.takeIf { it.isNotBlank() }?.let { stringResource(R.string.backup_preview_version, it) }
    val made = if (summary.createdAt > 0) {
        val at = Instant.ofEpochMilli(summary.createdAt).atZone(zone)
        val locale = currentLocale()
        stringResource(
            R.string.backup_preview_made,
            NoorFormat.gregorian(at.toLocalDate(), locale, numerals),
            NoorFormat.time(at, use24HourClock(), numerals, locale),
        )
    } else {
        stringResource(R.string.backup_preview_undated)
    }
    return listOfNotNull(made, version).joinToString(" · ")
}

/** One part of the backup and how much of it there is; "none" says it will be emptied. */
@Composable
private fun SummaryRow(title: String, value: String?) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = Noor.type.body, color = Noor.colors.textPrimary, modifier = Modifier.weight(1f))
        Text(
            value ?: stringResource(R.string.backup_preview_none),
            style = Noor.type.body,
            color = if (value == null) Noor.colors.textTertiary else Noor.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = NoorSpacing.sm),
        )
    }
}
