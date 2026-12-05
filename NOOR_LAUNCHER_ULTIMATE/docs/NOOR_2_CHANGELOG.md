# NOOR 2.0 — Luminous Quiet · Change log

Version **2.0.0** (versionCode 20000), built on NOOR 1.1.0 in the same source tree, in the five passes of
[NOOR_2_DESIGN_EVOLUTION.md](NOOR_2_DESIGN_EVOLUTION.md) §8. Each entry says **what** changed, **why**, and
**where** (files under `NOOR_LAUNCHER_ULTIMATE/`).

**Not changed, on purpose:** `applicationId`, the signing identity, the Room schema (still 3), the DataStore
settings, the backup format, permissions, network use, background services, libraries, and every byte of the
Quran, adhkar and prayer-time data and their sources. No feature was removed. Saved home layouts, folders and
the dock keep working as they are.

**Device status:** the build and every automated test pass (see [TEST_REPORT.md](TEST_REPORT.md)). **The
redesign has not been run on the Infinix HOT 60 Pro**: no phone or emulator was reachable from the build
environment. The checks that need the phone are in [TESTING.md §3.20](TESTING.md#320-نور-20--luminous-quiet).

---

## Pass 1 — Design tokens and primitives

| Change | Why | Files |
|---|---|---|
| Glass is **tonal and borderless**; only a **floating** surface (the dock, the home search pill, the AI composer) keeps the 1 dp top-lit edge (`glass(floating = true)`, `GlassSurface(floating)`). | Spec §1/§5: surfaces were all outlined alike, so nothing read as floating. Restraint, not more decoration. | `core/designsystem/.../component/Glass.kt` |
| New **`NoorDock`**: one floating capsule; its only state (something dragged over it would drop in) is a tonal lift plus a 28 × 3 dp mark at its top edge, so the state shows in shape as well as colour. | Spec §5: "one floating pill with a single quiet surface… active state uses a small cyan indicator or restrained tonal lift." | `core/designsystem/.../component/NoorDock.kt`, `core/designsystem/.../theme/NoorDimens.kt` (`dockIcon` 52 dp, `dockHeight` 76 dp) |
| **Motion:** press is 0.98 over 100 ms (`press()`); page changes are a fade with a 10 dp drift (`pageEnter()` 220 ms, `pageExit()` 180 ms, `pagePush`); the looping `pulse()` spec is **removed**, so nothing moves for decoration. All still snap with Reduce Motion, Battery Saver or animator scale 0. | Spec §3 motion rules and brief rule "no continuous decorative animation". | `theme/NoorMotion.kt`, `theme/NoorTransitions.kt`, `component/NoorFeedback.kt` |
| The **idle orb is still** (it turns only while listening, thinking or writing); edit-mode rings and the widget halo are steady. | Same rule; also saves frames on the target phone. | `component/NoorOrb.kt`, `feature/home/.../HomeScreen.kt`, `feature/widgets/.../WidgetStack.kt` |
| Page titles use **`headline`**; `largeTitle` removed. | Spec type scale: one page-title size, calmer than 1.1.0's 32/44. | `theme/NoorType.kt`, `component/NoorTopBar.kt` |
| New tokens **`track`** (empty part of a track) and **`numberSmall`** (13/18, tabular figures). | Needed by the prayer timeline; only tokens with a real use were added. | `theme/NoorColors.kt`, `theme/NoorType.kt` |
| New **`NoorChip`** (pass 3): a compact pill, either one choice of a group (accent when chosen, radio button to TalkBack) or an action; 48 dp touch area, 34 dp pill. `ChipsRow` now uses it. | Spec §4C/§4E: "compact chips with clear selected state", "not a wall of buttons". | `component/NoorPickers.kt` |
| Catalog shows every new token and component (dock at rest and as a drop target, floating glass, chips); the completeness test fails if a looping motion spec comes back; contrast test gains the timeline marks on the prayer card. | Spec §8 pass 1: "update component catalog and contrast tests". | `core/designsystem/src/debug/.../NoorCatalog.kt`, `src/testDebug/.../CatalogCompletenessTest.kt`, `CatalogScreenshotTest.kt`, `src/test/.../ContrastTest.kt` |

## Pass 2 — Home / Today and the dock

| Change | Why | Files |
|---|---|---|
| The **clock leads**; under it the Hijri date (with weekday) and the Gregorian in the quieter tone, **on one line when both fit**, otherwise one line each — a date is never broken in the middle and the separator never dangles. | Spec §4A.2–3. The 1.1.0 wrap split "1448 هـ" from its day. | `feature/home/.../TodayPage.kt` (`DateLine`) |
| **One prayer hero card**: "الصلاة القادمة", the name (gold) and time, the time left, a **five-prayer timeline**, then place and method as metadata. | Spec §4A.4. One intentional surface instead of stacked panels. | `TodayPage.kt` (`ReadyPrayerCard`) |
| **Timeline marks:** a small solid dot once a prayer has come, a ring while it is to come, the next one larger with a halo; **gold only for the next prayer**, the day gone in the secondary tone. The line's fill is **computed from the real times** (`progressToNext`): nothing before Fajr or on tomorrow's timetable, never an invented percentage. | Spec: "highlight only the next prayer", "never invent a percentage". The first gold-on-blue version failed the 3:1 contrast test on the cyan scheme (2.83–2.96), hence the neutral tone. | `TodayPage.kt`, `core/data/.../prayer/PrayerDisplay.kt` (`hasPassed`, `progressToNext`), `core/data/src/test/.../PrayerDisplayTest.kt` (+5) |
| With **large text or a narrow screen** the five are **listed one per row** (same marks) instead of being squeezed side by side; the choice is measured, not guessed from the font scale. | Spec §7: font scale through 200%. At 200% the names ran together. | `TodayPage.kt` (`TimelineRow` / `TimelineList`) |
| **Suggestions:** at most four, in one row, **without a card**, under a quiet "مقترحة الآن" heading. | Spec §4A.5. | `TodayPage.kt` (`SuggestionsRow`) |
| The **dock is one floating capsule** (`NoorDock`) with the library button as a quiet glass circle; while an app is dragged over it, it lifts and shows its mark. All slots, drag and drop, folders and long-press menus unchanged. | Spec §5. | `feature/home/.../HomeScreen.kt` |
| Callbacks, gestures, semantics (one merged description for the prayer card) and persistence are untouched. | Brief: "keep all callbacks, gestures, semantics and persistence". | — |

## Pass 3 — App Library, NOOR AI and Control Center

| Change | Why | Files |
|---|---|---|
| **Library:** one row of compact chips under the search field — the two views (by category, A–Z), a hairline, then every category. The chosen chip is the view on screen, so an opened category needs no header or back button of its own (Back still returns, and so does the view's chip). A category opened from its card scrolls its chip into view. | Spec §4C: "search field is the dominant control… categories become secondary navigation… compact category chips with clear selected state." | `feature/appdrawer/.../AppLibraryScreen.kt`, `res/values*/strings.xml` (unused `library_back` removed) |
| Search itself is **unchanged**: local first, Arabic normalisation, results grouped by source with headers, the empty state that teaches the next step (another word, add sources, web search), permissions asked only on demand, shortcuts, history. | Spec §4C and brief: keep local-first search and normalisation, no early permissions. | — |
| **NOOR AI:** the welcome orb is smaller (168 → 112 dp) and still when idle; suggestions are compact chips; the **composer is one floating bar** with attach (shown when the cloud assistant is ready), the text and one action button (Send, Stop or the microphone) inside it; the user's message sits in a quiet raised tone instead of a loud accent bubble; the top bar's status line carries a **lock** (answers on the phone) or a **spark** (cloud on). | Spec §4E. Consent, key, cloud opt-in, per-answer origin and "microphone only on tap" are unchanged. | `feature/ai/.../ChatScreen.kt`, `feature/ai/.../Composer.kt` |
| **Control Center in three groups:** (1) connectivity — airplane, mobile data, Wi-Fi, Bluetooth; (2) quick controls — flashlight, rotation lock, location, dark theme, battery saver; (3) live — media, brightness, volume, then the next prayer full width; then the four apps and the footer. **Every switch is the same round button.** Those that only open Android's page keep their arrow (one for the connectivity group, one per button in quick controls) and are buttons to TalkBack; flashlight, rotation and dark theme are real switches. Tile count unchanged; the grid still shrinks to fit rather than scroll. | Spec §4F: three clear groups, consistent toggle dimensions, handoff indicators, "avoid implying a setting changed if Android only opened a system panel". | `feature/controlcenter/.../ControlCenterScreen.kt` |

## Pass 4 — Islamic Center, Spaces, Privacy, Settings

| Change | Why | Files |
|---|---|---|
| **Islamic Center, "quiet sanctuary":** gold is kept for what is sacred and for the prayer at hand. On the hub the Quran, adhkar, prayer times and Qibla keep the gold mark; the tasbih counter, Hijri calendar, night screen and alarms take the neutral tone. On the hero the **prayer name** is now the gold element, the Hijri line is primary text and the time left is secondary (it was cyan). | Spec §4D: "gold only for sacred navigation and the active prayer". | `feature/islamic/.../HubPage.kt`, `IslamicComponents.kt` (`GlyphCircle(sacred)`, `ToolTile(sacred)`) |
| **Quran reader:** the surah heading is no longer a card — the name, then revelation · āyāt · juz' · page in a legible label, and a short gold rule. The reading page is the calmest in NOOR: only the text on the sky. | Spec §4D: "the Quran reading surface should be the calmest, most spacious screen". Text, numbering and markers untouched. | `feature/islamic/.../QuranPages.kt` (`SurahFrame`) |
| **Adhkar:** the tap hint and the source line move from 11 sp tertiary captions to the label size in the secondary tone, and a dhikr said more than once shows its total ("من 3") beside the ring that counts down what is left. | Spec §4D: "clear text hierarchy, count and progress; avoid tiny labels". | `feature/islamic/.../AdhkarPages.kt`, `app/src/test/.../AdhkarChapterPageTest.kt` (+1) |
| Tasbih (large count, one tap zone, reset in the bar behind a confirmation), Qibla (direction, accuracy notice when the compass needs calibrating, true-north note) and the true-black night screen already met the spec and were left as they are. | Spec §4D. | — |
| **Privacy:** the hero is a strong neutral glass with the shield in NOOR's accent, and allowed permissions are marked in the accent instead of gold; the gold belongs to the Islamic Center, so privacy keeps its own identity. Permission rows still show Android's real state; every explanation is unchanged. | Spec §4H and "clearer identities while remaining one family". | `feature/privacy/.../PrivacyCenter.kt` |
| **Identities, one family:** Islamic Center — gold and the eight-point star; Spaces — the driving hero with its road; Privacy — the accent shield; Settings — plain grouped lists like iOS Settings. Spaces and Settings already matched their spec items (one title, one explanation, a few real actions; grouped scannable lists, backup preview and confirmation) and were not reworked. | Spec §4G/§4H. | — |

## Pass 5 — Verification and release

| Change | Why | Files |
|---|---|---|
| Version **2.0.0**, versionCode **20000**. | Release label "NOOR 2.0 — Luminous Quiet". | `app/build.gradle.kts` |
| Full gate run from scratch (`--rerun-tasks`): unit, UI, accessibility, contrast, design-token guard, catalog, lint and **screenshot verification**; signed release and debug APKs; secrets check on the release APK. | Spec §8 pass 5. | [TEST_REPORT.md](TEST_REPORT.md) |
| Every screenshot re-recorded and reviewed by eye; **before/after pairs** in Arabic and English. | Brief delivery list. | `app/src/test/screenshots/`, `core/designsystem/src/test/screenshots/`, `docs/before-after/` |
| A **light-theme App Library** screenshot (`library_categories_light_ar`), over the home that stays dark. A light-theme *home* screenshot was tried first and dropped: `HomeActivity` always draws the home dark, so that picture showed a state the app never reaches. | Spec §8 pass 2: "light/dark themes". The App Library is the home-side screen that follows the theme, and it carries the new chips. | `app/src/test/.../ScreenshotTest.kt` |
| Docs: this log, the implementation status in the design evolution, CHANGELOG, TEST_REPORT, TESTING (device checklist §3.20), DESIGN_SYSTEM, FEATURES, README, INSTALL. | Brief delivery list. | `docs/`, `README.md` |

## Assumptions and decisions

- **Sample icons:** the letter tiles in screenshots stand in for real app icons, which NOOR draws as Android
  gives them; the spec's "reduce backplate weight" therefore has nothing to act on in NOOR's own drawing.
- **Themed (monochrome) icons** were not added: they need a new setting and touch the backup format, which this
  release must not change. Listed as future work.
- **Greeting / top row** (spec §4A.1) was not added: the spec allows it only with a reliable need and a real
  destination, and the search pill already holds that place.
- Where the 2.0 spec differs from 1.1.0, the spec won: headline page titles, a 10 dp page drift, press 0.98.
- The segmented control (Quran index) keeps its accent thumb, consistent with the chips' selected state.
- **Light theme, seen in the catalog:** an unselected chip, a day of the week or a stepper button inside a
  white settings card has almost no fill contrast against the card (white glass on white). Its label keeps
  its measured contrast and the chosen item is filled, so nothing is lost, but the control's outline is
  faint. This was the same in 1.1.0; a fill token for controls on light cards is future work.

## Not done, or needs the phone

See the list at the end of [TEST_REPORT.md](TEST_REPORT.md#7-ما-لم-ينجز-أو-يحتاج-الهاتف).
