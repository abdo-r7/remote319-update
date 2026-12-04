package com.noor.launcher.core.search.contacts

import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import com.noor.launcher.core.common.text.BidiText
import com.noor.launcher.core.common.text.MatchRank
import com.noor.launcher.core.common.text.TextMatch
import com.noor.launcher.core.search.SearchAction
import com.noor.launcher.core.search.SearchGlyph
import com.noor.launcher.core.search.SearchProvider
import com.noor.launcher.core.search.SearchQuery
import com.noor.launcher.core.search.SearchResult
import com.noor.launcher.core.search.SearchSource
import com.noor.launcher.core.search.SearchTarget
import javax.inject.Inject

/**
 * Contacts by name, nickname or number, with call and message buttons. Only after the user turned
 * the source on and allowed reading contacts; this never asks. Calls go through the phone app's
 * dialer, so nothing is ever called without the user pressing call there.
 */
class ContactsProvider @Inject constructor(
    private val directory: ContactsDirectory,
) : SearchProvider {
    override val source = SearchSource.CONTACTS

    override suspend fun prepare() {
        directory.contacts()
    }

    override fun release() = directory.forget()

    override suspend fun search(query: SearchQuery): List<SearchResult> {
        if (!directory.canRead()) return emptyList()
        val digits = query.phoneDigits()
        return directory.contacts()
            .mapNotNull { contact -> match(contact, query.normalized, digits) }
            // Equally good matches: favourites first, then the phone's own contact order.
            .sortedWith(compareByDescending<Match> { it.rank }.thenByDescending { it.contact.starred })
            .take(source.limit)
            .map { it.toResult() }
    }

    private class Match(val contact: Contact, val rank: MatchRank, val number: ContactNumber?)

    private fun match(contact: Contact, text: String, digits: String?): Match? {
        val byName = TextMatch.best(text, contact.names)
        val byNumber = digits?.let { d -> contact.numbers.map { it to numberRank(d, it.digits) }.maxByOrNull { it.second } }
        return when {
            byNumber != null && byNumber.second > byName -> Match(contact, byNumber.second, byNumber.first)
            byName > MatchRank.NONE -> Match(contact, byName, contact.numbers.firstOrNull())
            else -> null
        }
    }

    private fun Match.toResult(): SearchResult {
        val actions = number?.let { n ->
            listOf(
                SearchAction(SearchAction.Kind.CALL, SearchTarget.Activity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", n.number, null)))),
                SearchAction(SearchAction.Kind.MESSAGE, SearchTarget.Activity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", n.number, null)))),
            )
        }.orEmpty()
        return SearchResult(
            id = "contact:${contact.lookupKey}",
            source = source,
            title = contact.name,
            subtitle = number?.let { BidiText.ltr(it.number) },
            rank = rank,
            target = SearchTarget.Activity(Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.getLookupUri(contact.id, contact.lookupKey))),
            glyph = SearchGlyph.CONTACT,
            image = contact.photo,
            actions = actions,
        )
    }

    private companion object {
        /** Typed digits count as a number from the third one on, so "1" does not list everyone. */
        const val MIN_DIGITS = 3

        fun SearchQuery.phoneDigits(): String? {
            if (!normalized.all { it in '0'..'9' || it == ' ' || it == '+' || it == '(' || it == ')' }) return null
            return normalized.filter { it in '0'..'9' }.takeIf { it.length >= MIN_DIGITS }
        }

        fun numberRank(typed: String, digits: String): MatchRank = when {
            digits == typed -> MatchRank.EXACT
            digits.startsWith(typed) -> MatchRank.PREFIX
            digits.contains(typed) -> MatchRank.CONTAINS
            else -> MatchRank.NONE
        }
    }
}
