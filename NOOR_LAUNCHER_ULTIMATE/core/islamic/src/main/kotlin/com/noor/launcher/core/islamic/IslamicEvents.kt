package com.noor.launcher.core.islamic

import com.noor.launcher.core.model.HijriDate

/**
 * Days whose Hijri date is fixed and agreed upon. Dates with historical disagreement are
 * intentionally not listed.
 */
enum class IslamicEvent(val month: Int, val days: IntRange, val arabicName: String, val englishName: String) {
    HIJRI_NEW_YEAR(1, 1..1, "رأس السنة الهجرية", "Islamic New Year"),
    ASHURA(1, 10..10, "يوم عاشوراء", "Day of Ashura"),
    RAMADAN_START(9, 1..1, "بداية شهر رمضان", "First day of Ramadan"),
    EID_AL_FITR(10, 1..1, "عيد الفطر", "Eid al-Fitr"),
    DAY_OF_ARAFAH(12, 9..9, "يوم عرفة", "Day of Arafah"),
    EID_AL_ADHA(12, 10..10, "عيد الأضحى", "Eid al-Adha"),
    TASHREEQ(12, 11..13, "أيام التشريق", "Days of Tashreeq"),
    ;

    companion object {
        fun on(date: HijriDate): List<IslamicEvent> =
            entries.filter { it.month == date.month && date.day in it.days }

        fun inMonth(month: Int): List<IslamicEvent> = entries.filter { it.month == month }
    }
}
