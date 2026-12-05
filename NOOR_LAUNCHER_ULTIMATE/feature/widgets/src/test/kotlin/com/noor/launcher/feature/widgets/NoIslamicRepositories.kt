package com.noor.launcher.feature.widgets

import com.noor.launcher.core.data.islamic.QuranRepository
import com.noor.launcher.core.data.islamic.QuranSearchHit
import com.noor.launcher.core.data.islamic.TasbihRepository
import com.noor.launcher.core.islamic.quran.Ayah
import com.noor.launcher.core.islamic.quran.AyahRef
import com.noor.launcher.core.islamic.quran.QuranMetadata
import com.noor.launcher.core.islamic.tasbih.TasbihPhrase
import com.noor.launcher.core.islamic.tasbih.TasbihState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

/** A Quran with nothing read, for view model tests that don't show the Quran widget. */
internal object NoQuran : QuranRepository {
    override suspend fun metadata(): QuranMetadata = error("unused")
    override suspend fun surah(number: Int): List<Ayah> = emptyList()
    override suspend fun bismillah(): String = ""
    override suspend fun search(query: String, limit: Int): List<QuranSearchHit> = emptyList()
    override suspend fun prepareSearch() = Unit
    override val progress: Flow<AyahRef?> = flowOf(null)
    override suspend fun saveProgress(ref: AyahRef) = Unit
    override val bookmarks: Flow<List<AyahRef>> = flowOf(emptyList())
    override suspend fun setBookmarked(ref: AyahRef, bookmarked: Boolean) = Unit
}

/** A tasbih that never counts, for view model tests that don't show the tasbih widget. */
internal object NoTasbih : TasbihRepository {
    override fun observe(phrase: TasbihPhrase): Flow<TasbihState> = emptyFlow()
    override suspend fun save(phrase: TasbihPhrase, state: TasbihState) = Unit
}
