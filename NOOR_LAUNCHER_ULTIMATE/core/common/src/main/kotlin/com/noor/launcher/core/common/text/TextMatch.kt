package com.noor.launcher.core.common.text

/**
 * How well a text matches a search, from worst to best: compare with `<` and `>`. One scale for
 * every source (apps, settings, contacts, files), so the best result overall can be picked.
 */
enum class MatchRank {
    NONE,

    /** Found by something other than the visible text: an app's category or package name. */
    RELATED,

    /** The query appears inside a word: "قران" in "تطبيقالقران". */
    CONTAINS,

    /** Every word of the query starts a word of the text, in any order: "صلاه مواقيت". */
    ALL_WORDS,

    /** A word of the text starts with the query, also after the article "ال": "صلاه" in "مواقيت الصلاه". */
    WORD_PREFIX,

    /** The text starts with the query, with or without its article: "قران" in "القران الكريم". */
    PREFIX,

    /** The text is the query, with or without its article: "خلفيه" and "الخلفيه". */
    EXACT,
}

/** Ranks texts against a query. Both must already be [ArabicText.normalize]d. */
object TextMatch {

    /**
     * The article works both ways: "صلاه" finds "مواقيت الصلاه", and "الصلاه" finds "صلاه". Without
     * its article the query must still start the text or one of its words, so "الدين" does not
     * turn up "المدينه", which merely contains "دين".
     */
    fun rank(query: String, text: String): MatchRank {
        val direct = rankAsTyped(query, text)
        if (direct == MatchRank.EXACT || !query.hasArticle()) return direct
        val bare = rankAsTyped(query.substring(ARTICLE.length), text).takeIf { it >= MatchRank.WORD_PREFIX } ?: MatchRank.NONE
        return maxOf(direct, bare)
    }

    private fun rankAsTyped(query: String, text: String): MatchRank {
        if (query.isEmpty() || text.isEmpty()) return MatchRank.NONE
        // "خلفيه" is the same name as "الخلفيه".
        val bareText = if (text.hasArticle()) text.substring(ARTICLE.length) else text
        if (text == query || bareText == query) return MatchRank.EXACT
        if (text.startsWith(query) || bareText.startsWith(query)) return MatchRank.PREFIX
        val words = text.split(' ')
        if (words.any { it.startsWithWord(query) }) return MatchRank.WORD_PREFIX
        val tokens = query.split(' ')
        if (tokens.size > 1 && tokens.all { token -> words.any { it.startsWithWord(token) } }) return MatchRank.ALL_WORDS
        if (text.contains(query)) return MatchRank.CONTAINS
        return MatchRank.NONE
    }

    /** The best rank among several texts, such as a title and its other names. */
    fun best(query: String, texts: Iterable<String>): MatchRank {
        var best = MatchRank.NONE
        for (text in texts) {
            val rank = rank(query, text)
            if (rank > best) best = rank
            if (best == MatchRank.EXACT) break
        }
        return best
    }

    // At least three letters after it: "الله" is not the article and "له".
    private fun String.hasArticle(): Boolean = length >= ARTICLE.length + 3 && startsWith(ARTICLE)

    private fun String.startsWithWord(prefix: String): Boolean =
        startsWith(prefix) || (hasArticle() && startsWith(prefix, ARTICLE.length))

    private const val ARTICLE = "ال"
}
