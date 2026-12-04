package com.noor.launcher.core.islamic.tasbih

/**
 * The phrases offered by the tasbih counter. Only the words themselves, which every Muslim knows;
 * NOOR attaches no virtue or number to them (the user picks the target). [FREE] counts anything.
 */
enum class TasbihPhrase(val id: String, val arabic: String, val transliteration: String) {
    FREE("free", "", ""),
    SUBHAN_ALLAH("subhanallah", "سُبْحَانَ اللَّهِ", "Subḥān Allāh"),
    ALHAMDULILLAH("alhamdulillah", "الْحَمْدُ لِلَّهِ", "Al-ḥamdu lillāh"),
    ALLAHU_AKBAR("allahuakbar", "اللَّهُ أَكْبَرُ", "Allāhu akbar"),
    LA_ILAHA_ILLA_ALLAH("tahlil", "لَا إِلَٰهَ إِلَّا اللَّهُ", "Lā ilāha illā Allāh"),
    ASTAGHFIRULLAH("istighfar", "أَسْتَغْفِرُ اللَّهَ", "Astaghfiru Allāh"),
    SUBHAN_ALLAH_WA_BIHAMDIH("subhanallahwabihamdih", "سُبْحَانَ اللَّهِ وَبِحَمْدِهِ", "Subḥān Allāhi wa biḥamdih"),
    HAWQALA("hawqala", "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ", "Lā ḥawla wa lā quwwata illā billāh"),
    SALAWAT("salawat", "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ", "Allāhumma ṣalli ʿalā Muḥammad"),
    ;

    companion object {
        fun fromId(id: String?): TasbihPhrase = entries.firstOrNull { it.id == id } ?: FREE
    }
}

/** Targets the user can choose; 0 counts without a target. */
val TasbihTargets: List<Int> = listOf(33, 99, 100, 1000, 0)

data class TasbihState(
    val count: Int = 0,
    /** 0 = no target. */
    val target: Int = 33,
    /** Every tap ever made on this phrase. */
    val total: Long = 0,
) {
    /** The round is complete: the counter shows the target until the next tap starts over. */
    val reachedTarget: Boolean get() = target > 0 && count >= target

    /** 0..1 progress through the round (0 without a target). */
    val progress: Float get() = if (target > 0) (count.coerceAtMost(target).toFloat() / target) else 0f
}

enum class TasbihTick { COUNT, ROUND_COMPLETE }

object TasbihCounter {

    /** One tap. After a completed round the next tap starts a new one at 1. */
    fun tap(state: TasbihState): Pair<TasbihState, TasbihTick> {
        val start = if (state.reachedTarget) 0 else state.count
        val next = state.copy(count = start + 1, total = state.total + 1)
        return next to if (next.reachedTarget) TasbihTick.ROUND_COMPLETE else TasbihTick.COUNT
    }

    fun reset(state: TasbihState): TasbihState = state.copy(count = 0)

    fun withTarget(state: TasbihState, target: Int): TasbihState =
        state.copy(target = target.coerceAtLeast(0), count = if (target > 0) state.count.coerceAtMost(target) else state.count)
}
