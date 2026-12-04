# Third-party components

Everything NOOR ships that was written by someone else, with its licence. The licence texts in
[`licenses/`](licenses) are also packaged inside the APK (`assets/licenses/`), as the licences
require, and summarised in **Settings → About → Sources and licences**.

| Component | Used for | Licence | Where |
|---|---|---|---|
| [Adhan](https://github.com/batoulapps/adhan-java) 1.2.1 — © 2016 Batoul Apps | Astronomical prayer-time calculation (on device) | MIT — [`Adhan-MIT.txt`](licenses/Adhan-MIT.txt) | Maven dependency of `core:islamic` |
| IBM Plex Sans Arabic — © 2017 IBM Corp., Reserved Font Name "Plex" | UI typeface (Arabic and Latin) | SIL OFL 1.1 — [`IBM-Plex-Sans-Arabic-OFL-1.1.txt`](licenses/IBM-Plex-Sans-Arabic-OFL-1.1.txt) | `core/designsystem/src/main/res/font/noor_plex_arabic_*.ttf` (unmodified; files renamed only to satisfy Android resource naming) |
| IANA Time Zone Database `zone.tab` | City list: representative coordinates of each time zone | Public domain | `core/data/src/main/assets/tzdata/zone.tab` |
| Hijri (Umm al-Qura) calendar, city names | Dates and localized city names | Part of Android (ICU) — no copy shipped | `android.icu` at run time |
| AndroidX, Jetpack Compose, Kotlin, kotlinx.coroutines, Dagger/Hilt, Room, DataStore | App framework | Apache 2.0 | Maven dependencies |

Test-only (not in the APK): JUnit (EPL 1.0), Truth, Turbine, Robolectric, Roborazzi (Apache 2.0).

Not shipped yet (planned for the Islamic Center, Phase 5): Quran text from Tanzil.net (its terms
require the text unchanged with attribution) and the Amiri Quran font (SIL OFL 1.1). They are
added only together with their attribution.
