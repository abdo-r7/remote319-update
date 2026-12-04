package com.noor.launcher.core.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.noor.launcher.core.designsystem.component.ChoiceRow
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.model.AppCategory
import com.noor.launcher.core.model.LauncherApp

/**
 * Moves [app] to another App Library category. The first row is NOOR's own choice: picking it
 * removes the user's, so a choice is only ever stored when it differs from the automatic one.
 * [onPick] receives `null` for "automatic".
 */
@Composable
fun CategorySheet(app: LauncherApp, onPick: (AppCategory?) -> Unit, onDismiss: () -> Unit) {
    val arabic = isArabicUi()
    fun label(category: AppCategory) = if (arabic) category.arabicLabel else category.englishLabel
    val pick: (AppCategory?) -> Unit = { category -> onDismiss(); onPick(category) }
    NoorBottomSheet(onDismiss) {
        SheetAppHeader(app)
        SectionHeader(stringResource(R.string.category_title))
        // A row per category: the list scrolls when the text is large or the window short.
        GlassGroup(Modifier.verticalScroll(rememberScrollState())) {
            ChoiceRow(
                title = stringResource(R.string.category_automatic, label(app.automaticCategory)),
                selected = app.category == app.automaticCategory,
                onSelect = { pick(null) },
            )
            AppCategory.entries.filter { it != app.automaticCategory }.forEach { category ->
                GroupDivider()
                ChoiceRow(title = label(category), selected = app.category == category, onSelect = { pick(category) })
            }
        }
        Spacer(Modifier.size(NoorSpacing.xl))
    }
}
