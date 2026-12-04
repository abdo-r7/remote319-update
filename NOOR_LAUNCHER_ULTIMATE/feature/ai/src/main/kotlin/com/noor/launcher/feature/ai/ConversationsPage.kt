package com.noor.launcher.feature.ai

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import com.noor.launcher.core.ai.conversation.ConversationSummary
import com.noor.launcher.core.designsystem.component.EmptyState
import com.noor.launcher.core.designsystem.component.GlassGroup
import com.noor.launcher.core.designsystem.component.GroupDivider
import com.noor.launcher.core.designsystem.component.NoorIconButton
import com.noor.launcher.core.designsystem.component.NoorTopBar
import com.noor.launcher.core.designsystem.component.SectionHeader
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.ui.NoorConfirmDialog
import com.noor.launcher.core.ui.NoorFormat
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.currentLocale
import com.noor.launcher.core.ui.use24HourClock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** When a conversation was last touched, as the list groups them. */
internal enum class ConversationAge(@param:StringRes val labelRes: Int) {
    TODAY(R.string.ai_age_today),
    YESTERDAY(R.string.ai_age_yesterday),
    WEEK(R.string.ai_age_week),
    OLDER(R.string.ai_age_older),
    ;

    companion object {
        fun of(updatedAt: Long, today: LocalDate, zone: ZoneId): ConversationAge {
            val day = Instant.ofEpochMilli(updatedAt).atZone(zone).toLocalDate()
            return when {
                !day.isBefore(today) -> TODAY
                day == today.minusDays(1) -> YESTERDAY
                day.isAfter(today.minusDays(WEEK_DAYS)) -> WEEK
                else -> OLDER
            }
        }

        private const val WEEK_DAYS = 7L
    }
}

/**
 * Every conversation, newest first, grouped by when; each opens or goes. [now] is NOOR's clock,
 * the one conversations are stamped with.
 */
@Composable
internal fun ConversationsPage(
    conversations: List<ConversationSummary>?,
    currentId: Long?,
    now: ZonedDateTime,
    onBack: () -> Unit,
    onOpen: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var deleting by rememberSaveable { mutableStateOf<Long?>(null) }
    val zone = now.zone
    val today = now.toLocalDate()
    val locale = currentLocale()
    val numerals = LocalAppearance.current.numerals
    val use24h = use24HourClock()
    Column(modifier.fillMaxSize()) {
        NoorTopBar(stringResource(R.string.ai_conversations), onBack = onBack, backLabel = stringResource(R.string.ai_back))
        when {
            conversations == null -> Unit
            conversations.isEmpty() -> EmptyState(
                title = stringResource(R.string.ai_conversations_empty_title),
                message = stringResource(R.string.ai_conversations_empty_body),
                icon = NoorIcons.Message,
                modifier = Modifier.fillMaxWidth().padding(top = NoorSpacing.xxxl),
            )
            else -> {
                val groups = remember(conversations, today) { conversations.groupBy { ConversationAge.of(it.updatedAt, today, zone) }.toSortedMap() }
                LazyColumn(contentPadding = PaddingValues(bottom = NoorSpacing.xxxl)) {
                    groups.forEach { (age, list) ->
                        item(key = "h-$age") { SectionHeader(stringResource(age.labelRes)) }
                        item(key = "g-$age") {
                            GlassGroup {
                                list.forEachIndexed { i, conversation ->
                                    if (i > 0) GroupDivider()
                                    val at = ZonedDateTime.ofInstant(Instant.ofEpochMilli(conversation.updatedAt), zone)
                                    val time = if (age == ConversationAge.TODAY) {
                                        NoorFormat.time(at, use24h, numerals, locale)
                                    } else {
                                        NoorFormat.gregorian(at.toLocalDate(), locale, numerals)
                                    }
                                    ConversationRow(
                                        conversation = conversation,
                                        time = time,
                                        current = conversation.id == currentId,
                                        onOpen = { onOpen(conversation.id) },
                                        onDelete = { deleting = conversation.id },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    deleting?.let { id ->
        NoorConfirmDialog(
            title = stringResource(R.string.ai_delete_conversation_title),
            message = stringResource(R.string.ai_delete_conversation_body),
            confirmLabel = stringResource(R.string.ai_delete),
            dismissLabel = stringResource(R.string.ai_cancel),
            onConfirm = {
                deleting = null
                onDelete(id)
            },
            onDismiss = { deleting = null },
        )
    }
}

@Composable
private fun ConversationRow(conversation: ConversationSummary, time: String, current: Boolean, onOpen: () -> Unit, onDelete: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = ROW_HEIGHT)
            .clickable(role = Role.Button, onClick = onOpen)
            .padding(start = NoorSpacing.lg, end = NoorSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = NoorSpacing.md), verticalArrangement = Arrangement.spacedBy(NoorSpacing.xxs)) {
            Text(
                conversation.title,
                style = Noor.type.body,
                color = if (current) Noor.colors.accentGlow else Noor.colors.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(time, style = Noor.type.caption, color = Noor.colors.textSecondary)
        }
        NoorIconButton(NoorIcons.Trash, stringResource(R.string.ai_delete_named, conversation.title), tint = Noor.colors.textTertiary, onClick = onDelete)
    }
}

private val ROW_HEIGHT = NoorSpacing.xxxl * 2
