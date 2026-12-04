package com.noor.launcher.core.data.islamic

import android.content.Context
import com.noor.launcher.core.common.di.IoDispatcher
import com.noor.launcher.core.common.text.ArabicText
import com.noor.launcher.core.common.time.TimeSource
import com.noor.launcher.core.database.dao.QuranUserDao
import com.noor.launcher.core.database.dao.TasbihDao
import com.noor.launcher.core.database.entity.QuranBookmarkEntity
import com.noor.launcher.core.database.entity.QuranProgressEntity
import com.noor.launcher.core.database.entity.TasbihCounterEntity
import com.noor.launcher.core.islamic.adhkar.AdhkarChapter
import com.noor.launcher.core.islamic.adhkar.AdhkarParser
import com.noor.launcher.core.islamic.quran.Ayah
import com.noor.launcher.core.islamic.quran.AyahRef
import com.noor.launcher.core.islamic.quran.QuranMetadata
import com.noor.launcher.core.islamic.quran.QuranText
import com.noor.launcher.core.islamic.tasbih.TasbihPhrase
import com.noor.launcher.core.islamic.tasbih.TasbihState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.lang.ref.SoftReference
import javax.inject.Inject
import javax.inject.Singleton

/** NOOR's bundled religious texts (`assets/islamic/`). An interface so tests read them from disk. */
interface IslamicAssets {
    fun read(name: String): String

    companion object {
        const val QURAN_UTHMANI = "quran-uthmani.txt"
        const val QURAN_SEARCH = "quran-simple-clean.txt"
        const val QURAN_METADATA = "quran-data.xml"
        const val ADHKAR = "adhkar-hisn-al-muslim.tsv"
    }
}

@Singleton
class AndroidIslamicAssets @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : IslamicAssets {
    override fun read(name: String): String =
        context.assets.open("islamic/$name").use { it.readBytes().decodeToString() }
}

data class QuranSearchHit(val ref: AyahRef, val text: String)

interface QuranRepository {
    suspend fun metadata(): QuranMetadata

    /** The surah's ayahs in the Uthmani script, the first without the Bismillah (shown as its heading). */
    suspend fun surah(number: Int): List<Ayah>

    /** Al-Fatiha 1:1 as the Uthmani file writes it, shown above every surah but 1 and 9. */
    suspend fun bismillah(): String

    /**
     * Ayahs containing every word of [query], in mushaf order. Matching uses Tanzil's
     * simple-clean text with NOOR's Arabic normalisation; results show the Uthmani text.
     */
    suspend fun search(query: String, limit: Int = 50): List<QuranSearchHit>

    /** Reads the texts search needs ahead of the first query (search opens it off the main thread). */
    suspend fun prepareSearch()

    /** Where the reader stopped, or null before the first reading. */
    val progress: Flow<AyahRef?>
    suspend fun saveProgress(ref: AyahRef)

    val bookmarks: Flow<List<AyahRef>>
    suspend fun setBookmarked(ref: AyahRef, bookmarked: Boolean)
}

/**
 * Loads the Quran from the bundled Tanzil files on first use, off the main thread. The texts sit
 * behind soft references: Android can take the memory back while NOOR is in the background and they
 * are read again (tens of milliseconds) when next needed.
 */
@Singleton
class AssetQuranRepository @Inject constructor(
    private val assets: IslamicAssets,
    private val dao: QuranUserDao,
    private val time: TimeSource,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : QuranRepository {

    private val mutex = Mutex()
    private var metadata: QuranMetadata? = null
    private var uthmani = SoftReference<QuranText>(null)
    private var searchIndex = SoftReference<Array<String>>(null)

    override suspend fun metadata(): QuranMetadata = withContext(io) {
        mutex.withLock { metadata ?: QuranMetadata.parse(assets.read(IslamicAssets.QURAN_METADATA)).also { metadata = it } }
    }

    private suspend fun uthmani(): QuranText = withContext(io) {
        mutex.withLock {
            uthmani.get() ?: QuranText.parse(assets.read(IslamicAssets.QURAN_UTHMANI)).also { uthmani = SoftReference(it) }
        }
    }

    private suspend fun searchIndex(): Array<String> = withContext(io) {
        mutex.withLock {
            searchIndex.get() ?: QuranText.parse(assets.read(IslamicAssets.QURAN_SEARCH)).let { text ->
                Array(text.size) { ArabicText.normalize(text.raw(it)) }
            }.also { searchIndex = SoftReference(it) }
        }
    }

    override suspend fun surah(number: Int): List<Ayah> {
        val meta = metadata()
        return uthmani().ayahs(meta.surah(number))
    }

    override suspend fun bismillah(): String = uthmani().bismillah

    override suspend fun prepareSearch() {
        metadata()
        searchIndex()
        uthmani()
    }

    override suspend fun search(query: String, limit: Int): List<QuranSearchHit> {
        val words = ArabicText.normalize(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty() || words.sumOf { it.length } < MIN_QUERY_LETTERS) return emptyList()
        val meta = metadata()
        val index = searchIndex()
        val text = uthmani()
        val hits = mutableListOf<QuranSearchHit>()
        for (surah in meta.surahs) {
            for (ayah in 1..surah.ayahCount) {
                val i = surah.start + ayah - 1
                if (words.all { index[i].contains(it) }) {
                    hits += QuranSearchHit(AyahRef(surah.number, ayah), text.displayText(surah, ayah))
                    if (hits.size >= limit) return hits
                }
            }
        }
        return hits
    }

    override val progress: Flow<AyahRef?> =
        dao.observeProgress().map { it?.let { e -> AyahRef(e.surah, e.ayah) } }.distinctUntilChanged()

    override suspend fun saveProgress(ref: AyahRef) {
        dao.saveProgress(QuranProgressEntity(surah = ref.surah, ayah = ref.ayah, updatedAt = time.now().toInstant().toEpochMilli()))
    }

    override val bookmarks: Flow<List<AyahRef>> =
        dao.observeBookmarks().map { list -> list.map { AyahRef(it.surah, it.ayah) } }

    override suspend fun setBookmarked(ref: AyahRef, bookmarked: Boolean) {
        if (bookmarked) {
            dao.addBookmark(QuranBookmarkEntity(surah = ref.surah, ayah = ref.ayah, createdAt = time.now().toInstant().toEpochMilli()))
        } else {
            dao.removeBookmark(ref.surah, ref.ayah)
        }
    }

    companion object {
        /** "الله" alone matches thousands of ayahs; three letters is the shortest useful query. */
        const val MIN_QUERY_LETTERS = 3
    }
}

interface AdhkarRepository {
    suspend fun chapters(): List<AdhkarChapter>
    suspend fun chapter(id: Int): AdhkarChapter?

    /** Chapters whose title (Arabic or English) matches every word of [query]. */
    suspend fun searchChapters(query: String): List<AdhkarChapter>
}

@Singleton
class AssetAdhkarRepository @Inject constructor(
    private val assets: IslamicAssets,
    @param:IoDispatcher private val io: CoroutineDispatcher,
) : AdhkarRepository {
    private val mutex = Mutex()
    private var cache = SoftReference<List<AdhkarChapter>>(null)

    override suspend fun chapters(): List<AdhkarChapter> = withContext(io) {
        mutex.withLock { cache.get() ?: AdhkarParser.parse(assets.read(IslamicAssets.ADHKAR)).also { cache = SoftReference(it) } }
    }

    override suspend fun chapter(id: Int): AdhkarChapter? = chapters().firstOrNull { it.id == id }

    override suspend fun searchChapters(query: String): List<AdhkarChapter> {
        val words = ArabicText.normalize(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        return chapters().filter { chapter ->
            val haystack = ArabicText.normalize(chapter.arabicTitle + " " + chapter.englishTitle)
            words.all { haystack.contains(it) }
        }
    }
}

interface TasbihRepository {
    fun observe(phrase: TasbihPhrase): Flow<TasbihState>
    suspend fun save(phrase: TasbihPhrase, state: TasbihState)
}

@Singleton
class RoomTasbihRepository @Inject constructor(
    private val dao: TasbihDao,
    private val time: TimeSource,
) : TasbihRepository {
    override fun observe(phrase: TasbihPhrase): Flow<TasbihState> =
        dao.observeAll().map { all ->
            all.firstOrNull { it.id == phrase.id }?.let { TasbihState(it.count, it.target, it.totalCount) } ?: TasbihState()
        }.distinctUntilChanged()

    override suspend fun save(phrase: TasbihPhrase, state: TasbihState) {
        dao.upsert(TasbihCounterEntity(phrase.id, state.count, state.target, state.total, time.now().toInstant().toEpochMilli()))
    }
}
