package com.noor.launcher.core.ai

import android.content.Context
import com.noor.launcher.core.ai.key.ApiKeyStore
import com.noor.launcher.core.ai.key.KeyStatus
import com.noor.launcher.core.ai.local.LocalAssistant
import com.noor.launcher.core.ai.local.NoorIntent
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.data.settings.SettingsRepository
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchProvider
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * NOOR AI in search ("أوامر NOOR AI", as the brief puts it). A command NOOR understands on the
 * phone ("أضف مهمة…", "متى العصر", "افتح القبلة") gets a row that carries it out; a question it
 * doesn't, "Ask NOOR AI", when the online assistant is ready to answer it. Either opens NOOR AI
 * with the query in a new conversation.
 */
@Singleton
class AssistantSearchProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val local: LocalAssistant,
    private val settings: SettingsRepository,
    private val keys: ApiKeyStore,
) : SearchProvider {
    override val source = SearchSource.ASSISTANT

    override suspend fun prepare() {
        local.prepare()
        if (keys.status.value == null) keys.refresh()
    }

    override suspend fun search(query: SearchQuery): List<SearchResult> {
        val text = query.text
        if (text.length < MIN_LENGTH) return emptyList()
        val intent = local.understand(text)
        if (intent != null) {
            // The calculator and search itself already answer these, and a greeting is no command.
            if (intent is NoorIntent.Calculate || intent is NoorIntent.Search || intent is NoorIntent.Greeting) return emptyList()
            return listOf(row("assistant:command", text, context.getString(R.string.ai_search_command), MatchRank.PREFIX, text))
        }
        if (!looksLikeQuestion(text) || !cloudReady()) return emptyList()
        return listOf(row("assistant:ask", context.getString(R.string.ai_search_ask), text, MatchRank.RELATED, text))
    }

    private suspend fun cloudReady(): Boolean = settings.settings.first().ai.cloudAllowed && keys.status.value is KeyStatus.Stored

    private fun row(id: String, title: String, subtitle: String, rank: MatchRank, query: String) = SearchResult(
        id = id,
        source = source,
        title = title,
        subtitle = subtitle,
        rank = rank,
        target = SearchTarget.NoorAi(query),
        glyph = SearchGlyph.ASSISTANT,
    )

    companion object {
        private const val MIN_LENGTH = 2
        private const val QUESTION_WORDS = 3

        /** A question rather than a name being typed: several words, or a question mark. */
        fun looksLikeQuestion(text: String): Boolean {
            val trimmed = text.trim()
            return trimmed.endsWith('?') || trimmed.endsWith('؟') || trimmed.split(Regex("\\s+")).size >= QUESTION_WORDS
        }
    }
}
