# NOOR 2.0 — Design Evolution
## Apple-inspired, Islamic-first, Android-native visual direction
**Target:** Infinix HOT 60 Pro (X6885) · Android 15 / XOS 15  
**Baseline:** NOOR Launcher 1.0.0 · 5 December 2026

---

## 1. Design audit — what exists today

The supplied source is not a starter mock-up. It already contains a complete launcher architecture and twelve implemented phases. The README and test report document 881 passing automated tests and 131 verified screenshot baselines. The physical Infinix device has not yet been tested.

The current visual language already has strong foundations:
- Midnight navy, electric blue, neon cyan, pearl white and restrained sacred gold.
- Arabic-first RTL, scalable typography and accessibility checks.
- Layered glass surfaces without expensive real-time blur.
- A dynamic prayer-day wallpaper, app library, Islamic center, NOOR AI, widgets, Control Center, privacy, performance and backup flows.

### What the supplied screenshots show that should evolve
1. **The home screen is too card-dense.** Clock, prayer information and suggestions read as separate stacked panels instead of one intentional “Today” experience.
2. **The visual hierarchy is not strong enough.** The clock is beautiful, but the page does not establish a clear primary action or a calm secondary-information rhythm.
3. **App icons are visually louder than their labels.** The colorful icon tiles compete with the dark-blue environment and make the page feel more like a utility grid than a premium launcher.
4. **Several secondary screens share the same card treatment.** Islamic Center, Spaces, Privacy and Settings need clearer identities while remaining one family.
5. **The Control Center is capable but visually busy.** Grouping, tile priority and whitespace can be more deliberate.
6. **NOOR AI needs a more distinctive assistant identity.** The orb is a good anchor; the conversation surface should feel calmer and more editorial.
7. **The bottom dock should feel like a single floating instrument.** It currently reads as a row of separate colorful tiles inside a capsule.

Do not “fix” these by adding more gradients, blur, glow or decoration. The upgrade is about restraint, hierarchy, rhythm and purposeful motion.

---

## 2. New design concept: Luminous Quiet

**Brand promise:** “نورك… بوضوح وطمأنينة.”

A premium interface that combines:
- Apple-like clarity: fewer competing elements, large typography, deliberate spacing, quiet surfaces.
- Android freedom: user-controlled layouts, app icons, widgets, intents and system integrations.
- Islamic warmth: the prayer experience is a first-class part of the day, not a decorative theme.
- NOOR identity: midnight blue, luminous cyan and a very selective sacred-gold accent.

### Visual principles
1. One dominant focal point per screen.
2. One primary action per visible section.
3. Use surfaces only to group related information.
4. Prefer tonal separation over outlines.
5. Gold is reserved for prayer, Quran, Qibla and sacred moments.
6. Cyan is for active state, focus and actionable controls.
7. Do not use glow as decoration; use it only to explain state.
8. Preserve 48dp minimum touch targets and WCAG contrast.
9. Respect system font scaling, RTL/LTR and Reduce Motion.
10. Never trade frame stability or battery life for visual effects.

---

## 3. Design language

### 3.1 Colour roles
Keep the existing brand palette and semantic token architecture. Do not replace raw palette values or bypass `Noor.colors`.

| Role | Direction | Usage |
|---|---|---|
| Canvas | Midnight navy with a subtle vertical atmosphere | Main background |
| Elevated surface | Navy raised, opaque enough for legibility | Cards and sheets |
| Quiet surface | Glass at low opacity | Secondary grouping only |
| Primary action | Electric blue deep | Main buttons and selected controls |
| Focus | Neon cyan | Focus ring, active icon, live progress |
| Sacred accent | Sacred gold | Prayer, Quran, Qibla, Islamic moments only |
| Text primary | Pearl white | Main content |
| Text secondary | Existing contrast-safe secondary token | Metadata and descriptions |
| Destructive | Existing danger token | Delete, remove, reset only |

**Avoid:** gradients behind every card, multiple accent colours in one component, gold on generic navigation, neon outlines around inactive elements.

### 3.2 Shape and surface
- Main hero surface: 30–34dp continuous corner.
- Standard cards: 24–28dp.
- Compact controls: 16–20dp.
- Use a thin top-lit edge only on the most important floating surfaces.
- Prefer one solid elevated surface over several nested translucent surfaces.
- Do not introduce RenderEffect/backdrop blur.
- No more than two visible surface elevations on one screen.

### 3.3 Typography
Use the existing IBM Plex Sans Arabic family and existing semantic typography scale.
- Screen title: `headline` / `title`, not oversized decorative text.
- Hero time: retain the light clock style; reduce surrounding copy.
- Main data: `number` / `display` with tabular figures.
- Metadata: use `label` and `caption` sparingly; do not put essential information in caption size.
- Quran remains on Amiri Quran only.
- Arabic line height must remain comfortable; do not compress Arabic to imitate Latin UI.

### 3.4 Motion
- Screen transitions: 180–240ms, fade + 8–12dp translation.
- Press feedback: 90–120ms scale to 0.98 with subtle haptic when enabled.
- Sheet entrance: 220–280ms spring, no overshoot that shifts content.
- Reorder: animate only the moved item and its destination.
- Avoid infinite decorative animations.
- Follow `reduceMotion`, system animation scale and power-save state.
- Do not animate clock digits every second with expensive layout transitions.

---

## 4. Screen-by-screen redesign

### A. Today / Home — the signature screen
**Goal:** Make the first screen feel like a calm personal dashboard, not a stack of widgets.

Recommended hierarchy:
1. Compact top row: greeting/context on one side, profile/settings entry on the other (only if an existing destination can be wired; no dead button).
2. Large live clock, visually centered with generous breathing room.
3. One compact date line with Hijri as the primary Islamic date and Gregorian as quiet secondary text.
4. **Prayer hero:** one wide, premium surface with:
   - “الصلاة القادمة” as the section label.
   - Prayer name as the main content.
   - Time and remaining duration with clear hierarchy.
   - A restrained progress indicator only if its exact progress can be computed from actual prayer data. Never invent a percentage.
   - A compact five-prayer timeline below; highlight only the next prayer.
   - Location/method as secondary metadata.
5. Suggestions: show up to four apps in a clean row without an enclosing card unless the grouping is meaningful.
6. Keep the dock floating above the bottom inset with a single material surface.

Rules:
- Do not show a greeting if the app has no reliable locale/time context.
- Do not show a prayer countdown if prayer state is unavailable.
- Preserve current click actions, location setup and accessibility semantics.
- On short screens, allow scrolling rather than clipping.

### B. App pages
- Make the grid quieter: consistent icon size and baseline, labels with enough contrast.
- Reduce the visual weight of icon backplates where the app's own icon is already colourful.
- Keep the user's chosen grid, labels, folders, drag-and-drop and long-press menus.
- Use a subtle selected/edit state; do not animate every icon continuously.
- Maintain app launch bounds and existing transition behaviour.

### C. App Library & Search
- Search field is the dominant top control.
- Search results appear immediately; categories become secondary navigation.
- Use compact category chips with clear selected state.
- Group results by source with section headers, not nested cards.
- Keep Arabic normalization, local-first search and permission-on-demand behaviour unchanged.
- Empty state should teach the next useful action, not show decorative art alone.

### D. Islamic Center
Give it a distinctive “quiet sanctuary” identity without changing religious content:
- Gold only for sacred navigation and the active prayer.
- Quran reading surface should be the calmest, most spacious screen.
- Adhkar: clear text hierarchy, count and progress; avoid tiny labels.
- Tasbih: large count, one obvious tap zone, undo/reset separated.
- Qibla: direction and calibration state must remain explicit and honest.
- Night screen remains true black with dim amber.

No Quran, hadith, adhkar or prayer-time text may be rewritten, paraphrased or regenerated as part of visual polish. Preserve source bytes and provenance checks.

### E. NOOR AI
- Make the orb smaller and quieter when idle; let the conversation own the screen.
- User messages and assistant responses should be visually distinct but not oversized chat bubbles.
- Suggested prompts should be compact chips, not a wall of buttons.
- Composer should be a single floating bar with voice and send actions.
- Consent, cloud status, data sent and local/offline state must remain explicit.
- No microphone listening unless the user explicitly taps it.
- Preserve the existing Claude cloud opt-in, user-supplied key and local-first behaviour.

### F. Control Center
Reorganize into three clear groups:
1. Connectivity: Wi-Fi, Bluetooth, mobile/network and airplane mode.
2. Quick controls: flashlight, rotation, location, dark mode and battery saver.
3. Live status: brightness, volume, media and next prayer.

Rules:
- Primary toggles use consistent tile dimensions.
- Secondary/system-only actions retain their Android handoff indicator.
- Avoid implying a setting changed if Android only opened a system panel.
- Do not increase tile count beyond what fits comfortably on the device.

### G. Spaces
- Treat Driving, Travel, Night, Tasks and Entertainment as focused modes.
- Each space gets one strong title, one short explanation and a small set of high-value actions.
- Driving keeps large thumb-reachable targets and minimal text.
- Tasks prioritizes the input and completion list.
- Travel foregrounds current prayer and Qibla without duplicating the entire Islamic Center.
- Do not display unfinished spaces or controls with no real action.

### H. Privacy & Settings
- Settings become grouped, scannable lists with concise descriptions.
- High-risk privacy actions get a separate confirmation surface.
- Permission rows show real Android permission state, not a simulated status.
- Explain what stays on-device and what may leave the phone.
- Keep backup/restore preview and explicit confirmation flow intact.

---

## 5. Dock and navigation

The dock should become NOOR's signature component:
- One floating pill with a single quiet surface.
- Consistent icon optical size, not just identical dp size.
- Four or five user-configurable slots as supported by the current model.
- Library/search affordance must remain discoverable and accessible.
- Active state uses a small cyan indicator or restrained tonal lift.
- No per-icon neon gradients.
- Respect gesture navigation insets and landscape layout.

Do not change persisted layout schema or silently reorder the user's apps.

---

## 6. Infinix HOT 60 Pro performance constraints

The target device is the Infinix HOT 60 Pro (X6885), Android 15 / XOS 15.

- No real-time blur, shader-heavy transitions or animated particle fields.
- Avoid large bitmap backgrounds and repeated image decoding.
- Keep Compose recomposition local; do not move clock ticks into the whole home tree.
- Use stable keys in all lazy collections.
- Keep app icon loading cached and asynchronous.
- Respect 60Hz power-saving mode and the existing refresh-rate policy.
- Test cold start, warm start, app drawer scroll, gesture latency, memory and idle battery on the physical phone.
- No performance claims until measured on the actual device.

---

## 7. Accessibility and internationalization gates

Every redesigned screen must preserve:
- RTL and LTR layout correctness.
- Arabic numerals and locale settings.
- TalkBack labels and logical traversal order.
- Minimum 48dp touch targets.
- Contrast checks from the existing design-system test suite.
- Font scale through 200% and larger display size.
- Reduce Motion and system animation scale.
- Keyboard and switch-access support where already available.
- No essential state communicated by colour alone.

---

## 8. Implementation plan

### Pass 1 — Design tokens and reusable primitives
- Audit existing tokens and component catalog.
- Add only semantic tokens that have a real usage.
- Refine spacing, surface hierarchy, icon optical alignment and dock primitive.
- Update component catalog and contrast tests.

### Pass 2 — Home signature experience
- Redesign TodayPage and dock without changing view models or persistence.
- Preserve all callbacks and semantics.
- Add/update screenshot tests for Arabic, English, 360dp width, large text and light/dark themes.

### Pass 3 — Library, AI and Control Center
- Refine hierarchy and density.
- Preserve all existing features and Android handoffs.
- Verify gesture conflicts and system insets.

### Pass 4 — Islamic Center, Spaces, Privacy and Settings
- Apply distinct but coherent screen identities.
- Keep religious source data byte-identical.
- Preserve permission and privacy explanations.

### Pass 5 — Device validation and release
- Run all unit, UI, accessibility, contrast, lint and screenshot verification tests.
- Build debug and release APKs.
- Install on the actual Infinix HOT 60 Pro.
- Verify default launcher role, reboot, XOS battery management, notifications, exact alarms, widgets, system panels, TalkBack and backup/restore.
- Record real performance measurements. Do not mark device validation complete until it is performed.

---

## 9. Definition of done

A screen is not complete because it looks attractive in one screenshot. It is complete only when:
- All visible controls perform real actions.
- Existing features and saved user arrangements are preserved.
- No religious content or source text changes.
- Contrast and touch-target tests pass.
- Arabic/English and font scaling screenshots are reviewed.
- Reduce Motion and power-save modes remain correct.
- No new permission, network request, analytics or background service is added without explicit justification.
- The complete automated suite passes.
- Physical-device validation is documented separately from emulator/Robolectric results.

**Release label proposal:** NOOR 2.0 — Luminous Quiet  
**Do not change applicationId, signing identity, database schema, backup format or user data migrations as part of a visual-only redesign.**

---

## 10. Implementation status — NOOR 2.0.0

Implemented on 5 December 2026 in the existing source tree, on top of NOOR 1.1.0 (the 1.0.0 baseline above plus
the 1.1.0 interface release), in the five passes of §8. Every change, its reason and its files are listed in
[NOOR_2_CHANGELOG.md](NOOR_2_CHANGELOG.md); the automated results are in [TEST_REPORT.md](TEST_REPORT.md).

**Key:** ✅ done in 2.0.0 · ◐ already met before 2.0, kept as it was · ⏳ needs the physical phone · ✗ not done, with
the reason.

**Device status, stated once and plainly:** nothing in this release has been run on the Infinix HOT 60 Pro. The build
environment has no emulator (no KVM) and no phone was connected. Everything marked ✅ is verified by automated tests
and by reviewing the Robolectric screenshots, not on the device.

### 10.1 The seven audit findings (§1)

| # | Finding | Status | What was done |
|---|---|---|---|
| 1 | Home too card-dense | ✅ | One prayer hero card instead of stacked panels; suggestions without a card; the date as one line under the clock |
| 2 | Weak hierarchy | ✅ | The clock leads, then the dates, then the one card (§4A) |
| 3 | Icons louder than labels | ✗ | NOOR draws each app's own icon as Android supplies it, in the shape the user chose; there is no NOOR backplate to quieten. Themed (monochrome) icons would need a new setting and touch the backup format, which this release may not change. Future work |
| 4 | Secondary screens look alike | ✅ | Islamic Center: gold and the star, only for what is sacred. Privacy: the accent shield. Spaces (driving hero) and Settings (grouped lists) already had their own faces ◐ |
| 5 | Control Center busy | ✅ | Three groups, one round toggle shape, handoff arrows kept (§4F) |
| 6 | AI identity | ✅ | Smaller orb that is still when idle; calm messages; one floating composer (§4E) |
| 7 | Dock as separate tiles | ✅ | `NoorDock`: one floating capsule, one quiet surface (§5) |

### 10.2 Design language (§3)

| Rule | Status | Note |
|---|---|---|
| Palette and `Noor.colors` kept, no raw colours | ✅ | Enforced by `DesignTokenGuardTest`. Two tokens added with a real use: `track`, `numberSmall` |
| Gold only for prayer, Quran, Qibla, sacred moments | ✅ | Hub tools, Privacy badges and the timeline's past prayers moved off gold |
| Thin top-lit edge only on floating surfaces | ✅ | `glass(floating = true)`: dock, home search pill, AI composer |
| Hero 30–34 dp, cards 24–28 dp, controls 16–20 dp | ✅ | Existing radii: prayer hero 32 dp (`extraLarge`), cards 24 dp (`large`), controls 18 dp (`medium`) |
| No RenderEffect / backdrop blur | ✅ | None in the code (glass is tonal) |
| Titles `headline`, not oversized | ✅ | `largeTitle` (32/44) removed; `NoorTopBar` uses `headline` |
| Tabular figures for data | ✅ | `numberSmall` for the timeline times |
| No essential information in caption size | ✅ | Adhkar hint and source moved to `label` |
| Quran on Amiri Quran only | ◐ | Unchanged |
| Transitions 180–240 ms, fade + 8–12 dp | ✅ | `pageEnter` 220 ms / `pageExit` 180 ms, 10 dp drift |
| Press 90–120 ms to 0.98 | ✅ | `press()` 100 ms, 0.98 |
| No infinite decorative animation | ✅ | `pulse()` removed; idle orb, edit rings and widget halo are still. The star twinkle of the dynamic sky remains an opt-in setting, **off by default**, and stops with Reduce Motion or Battery Saver ◐ |
| Reduce Motion, animator scale, power save | ✅ | Every new motion reads `Noor.motion`, which snaps in all three |

### 10.3 Screens (§4) and dock (§5)

| Spec | Status | Note |
|---|---|---|
| A. Today | ✅ | Clock, one date line (never broken mid-date), prayer hero with a five-prayer timeline whose fill comes only from real prayer times, place and method as metadata, up to four suggestions without a card. The greeting row (A.1) was **not added**: the spec allows it only with a reliable need and a real destination, and the search pill holds that place |
| B. App pages | ◐ | Grid, labels, folders, drag and drop and menus unchanged; edit state already steady. Icon backplates: see finding 3 |
| C. Library & Search | ✅ | Search dominant; one chip row (views + categories) with a clear selected state; results grouped by source; empty state teaches the next step ◐; normalisation and permission-on-demand unchanged |
| D. Islamic Center | ✅ | Gold only for sacred tools and the active prayer; calmest Quran page; adhkar hierarchy and totals. Tasbih, Qibla (calibration notice) and the night screen already met the spec ◐ |
| E. NOOR AI | ✅ | All seven bullets; consent, key, cloud opt-in and tap-to-listen unchanged |
| F. Control Center | ✅ | Three groups, consistent toggles, handoff indicators, no setting shown as changed when only a panel opened, tile count unchanged |
| G. Spaces | ◐ | Already one title, one explanation and a few real actions per space; driving targets large. Not reworked |
| H. Privacy & Settings | ✅ / ◐ | Privacy given its own identity; real permission state and every explanation unchanged. Settings already grouped and scannable, with backup preview and confirmation ◐ |
| §5 Dock | ✅ | One floating pill; 52 dp icons in every slot; library button kept; drop state is a tonal lift **and** a mark (not colour alone); no per-icon neon; persisted layout untouched. Landscape was not re-checked ⏳ |

### 10.4 Performance (§6) and accessibility (§7)

| Gate | Status | Evidence |
|---|---|---|
| No blur, shaders, particles, large bitmaps | ✅ | Code review; no new drawable or bitmap |
| Clock ticks stay local | ◐ | Unchanged structure |
| Stable keys in lazy lists | ✅ | The new chip row is keyed like every other list |
| Measured cold/warm start, scroll, gestures, memory, battery | ⏳ | Not measured: no device. No performance claim is made |
| RTL and LTR | ✅ | Arabic and English screenshots of every redesigned screen |
| Arabic numerals and locale | ✅ | Unchanged formatting (`NoorFormat`); English and Arabic shots |
| TalkBack labels and order | ✅ automated / ⏳ by ear | Semantics tests (merged prayer card, radio chips, switch vs button toggles) |
| 48 dp touch targets | ✅ | Chips, toggles and dock checked by the touch-target tests |
| Contrast | ✅ | `ContrastTest`, including the new timeline marks on the prayer card in all four schemes |
| Font scale 200% and display size | ✅ | Timeline lists the prayers one per row when they do not fit; 130%/200% and 360 dp shots |
| No state by colour alone | ✅ | Timeline: dot, ring or haloed dot; chips: fill plus selected state for TalkBack; dock: lift plus mark |

### 10.5 Plan (§8) and definition of done (§9)

| Item | Status |
|---|---|
| Passes 1–4 | ✅ built and tested one by one before the next began (commits `d119cc4`, `3c75338`) |
| Pass 5: unit, UI, accessibility, contrast, lint, screenshot verification | ✅ one full run from scratch (`--rerun-tasks`), see [TEST_REPORT.md](TEST_REPORT.md) |
| Pass 5: debug and release APKs | ✅ signed with the same keys as every earlier version |
| Pass 5: install on the phone; launcher role, reboot, XOS battery, notifications, exact alarms, widgets, system panels, TalkBack, backup/restore; real measurements | ⏳ [TESTING.md §3.20](TESTING.md#320-نور-20--luminous-quiet) |
| Every visible control performs a real action | ✅ No new control without an action; the Control Center's handoffs are marked |
| Saved arrangements preserved | ✅ No change to Room (schema 3), DataStore keys or the backup format |
| No religious text changed | ✅ The bundled Quran and adhkar files are untouched and still pass their checksum tests |
| No new permission, network request, analytics or service | ✅ Compared from the built release APK |
| Device validation documented apart from automated results | ✅ This section, TEST_REPORT §5–§7 and TESTING §3.20 |

### 10.6 Deviations and decisions

- **Spec over 1.1.0 where they differ:** `headline` page titles instead of 1.1.0's large titles; a 10 dp page drift
  instead of 1.1.0's slide across a third of the width; press 0.98 instead of 0.97.
- **Segmented control kept** for the Quran index (three peer views), with its accent thumb, matching the chips' selected
  state. The App Library moved from it to chips, because its categories joined the same row.
- **Timeline colours:** the first version drew past prayers in a deep gold; on the cyan scheme it measured 2.83–2.96:1
  against the card (below 3:1), so past prayers use the secondary tone and gold stays with the next prayer alone.
- **Light theme:** the home, Smart Tools, NOOR AI and the Control Center stay dark in both themes (they sit on NOOR's
  night sky, as `HomeActivity` already enforces); the App Library and the pages opened from it follow the chosen theme.
  A light-theme App Library screenshot was added for the new chips.
