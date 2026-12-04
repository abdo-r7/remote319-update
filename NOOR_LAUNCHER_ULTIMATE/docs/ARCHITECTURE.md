# NOOR — Architecture

> **ملخص بالعربية:** نور مبني بـ Kotlin وJetpack Compose على نمط Clean Architecture + MVVM،
> مقسّم إلى وحدات (modules) صغيرة: طبقة `core` مشتركة، وطبقة `feature` لكل شاشة، وتطبيق `app`
> يجمعها. لا تعتمد ميزة على ميزة أخرى. كل تكامل مع النظام (التطبيقات المثبتة، الموقع، الدور
> الافتراضي) مخفي خلف واجهة (interface) لها نسخة وهمية في الاختبارات. البيانات محلية بالكامل:
> Room لتخطيط الشاشة والسجلات، وDataStore للإعدادات. لا يوجد إذن إنترنت في هذا الإصدار.

Version 1.0.0-alpha07 · target device Infinix HOT 60 Pro (X6885), Android 15 / XOS 15.

## 1. Principles

1. **The launcher must never stall.** Nothing heavy runs on the main thread. Icons are rendered and
   masked on a background dispatcher and cached. Lists are lazy. There is no permanent background
   service.
2. **Real data only.** Prayer times are calculated on the device (Adhan library). The Hijri date
   comes from Android's ICU (Umm al-Qura). App data comes from `LauncherApps`. Nothing is faked.
   When data is missing (no location yet), the UI says so and offers the fix.
3. **Official APIs only.** No root, no hidden APIs, no reflection into the system. NOOR becomes the
   home app through `RoleManager.ROLE_HOME`, which the user approves.
4. **One-way dependencies.** `app → feature → core`. A feature never depends on another feature.
   `core:model` depends on nothing.
5. **Testable by construction.** Every system integration has an interface in `core:data` and a fake
   in `core:testing`. ViewModels and repositories are tested on the JVM, and Compose screens with
   Robolectric.

## 2. Module map

```mermaid
graph TD
  app --> feature_home[feature:home]
  app --> feature_appdrawer[feature:appdrawer]
  app --> feature_settings[feature:settings]
  app --> feature_islamic[feature:islamic]
  app --> feature_widgets[feature:widgets]
  feature_home --> core_ui[core:ui]
  feature_islamic --> core_ui
  feature_widgets --> core_ui
  feature_widgets --> core_islamic
  feature_islamic --> core_search
  feature_appdrawer --> core_ui
  feature_settings --> core_ui
  feature_appdrawer --> core_search[core:search]
  feature_settings --> core_search
  core_search --> core_data
  core_ui --> core_designsystem[core:designsystem]
  core_ui --> core_data[core:data]
  core_data --> core_database[core:database]
  core_data --> core_datastore[core:datastore]
  core_data --> core_islamic[core:islamic]
  core_data --> core_common[core:common]
  core_designsystem --> core_model[core:model]
  core_islamic --> core_model
  core_database --> core_model
  core_datastore --> core_model
  core_common --> core_model
```

| Module | Responsibility | Key types |
|---|---|---|
| `app` | The process and window. Hosts `HomeActivity` (the HOME activity, which lays the App Library and Smart Tools over the home, because features never depend on each other), `SettingsActivity`, `IslamicActivity` (the Islamic Center, in its own task, with its own icon and shortcuts) and `AddWidgetActivity` (Android's steps for adding another app's widget). Hilt entry point, window tuning (refresh rate, wallpaper flag), theme wiring, the prayer-alert receivers and the optional gesture service, because each needs a manifest entry. | `NoorApplication`, `HomeActivity`, `IslamicActivity`, `AddWidgetActivity`, `IslamicShortcuts`, `PrayerAlertReceiver`, `PrayerAlertRescheduleReceiver`, `WindowTuning` |
| `core:model` | Plain Kotlin models shared by every layer. No Android dependency except where unavoidable. | `LauncherApp`, `AppKey`, `HomeItem`, `NoorSettings`, `Prayer`, `GestureAction`, `SmartWidget`, `WidgetSize`, `WidgetFrame`, `AppWidgetSpec` |
| `core:common` | Utilities without UI: Arabic/Latin search normalisation and match ranking, bidi isolation for numbers, numerals, time source, device conditions (Battery Saver, animator scale), coroutine dispatchers. | `ArabicText`, `TextMatch`, `BidiText`, `Numerals`, `TimeSource`, `DeviceConditions` |
| `core:designsystem` | Design tokens and base components. The **only** place that declares colours. | `NoorPalette`, `NoorColors`, `NoorTypography`, `NoorShapes`, `NoorMotion`, `Glass`, `NoorIcons`, `NoorDynamicWallpaper` |
| `core:ui` | Composables shared by features that need data types: app icon and tile, app actions sheet (with the app's shortcuts), category sheet, shortcut icon, formatting, localised place names, gesture action names and the gesture service explanation, a confirm dialog. | `AppIcon`, `AppTile`, `AppActionsSheet`, `CategorySheet`, `ShortcutIcon`, `NoorFormat`, `displayName()`, `gestureActionLabel`, `GestureServiceSheet`, `NoorConfirmDialog` |
| `core:database` | Room database `noor.db` (schema v2, migrated automatically from v1) and DAOs. | `NoorDatabase`, `LauncherItemDao`, `SmartToolDao`, `FirstRunDao`, … |
| `core:datastore` | DataStore Preferences → `NoorSettings`. | `SettingsDataSource` |
| `core:islamic` | Pure-JVM Islamic logic: prayer times, next-prayer logic, Hijri conversion and month layout, Qibla bearing and compass smoothing, moon phase, Islamic events, method recommendation, IANA zone table, Quran text and metadata parsing, the adhkar file, and alert planning. No Android dependency, so all of it is tested on the JVM. | `PrayerTimesCalculator`, `NextPrayerResolver`, `HijriConverter`, `HijriMonth`, `Qibla`, `HeadingSmoother`, `QiblaAlignment`, `QuranText`, `QuranMetadata`, `AdhkarParser`, `PrayerAlertPlanner` |
| `core:data` | Repositories: the single source of truth for each kind of data. | `AppsRepository`, `AppCategoryOverrides`, `ShortcutsRepository`, `IconRepository`, `HomeLayoutRepository`, `PrayerRepository`, `LocationRepository`, `UsageRepository`, `SearchHistoryRepository`, `SettingsRepository`, `DefaultHomeManager`, `PackageJanitor`, `GestureService`, `QuranRepository`, `AdhkarRepository`, `TasbihRepository`, `PrayerAlertScheduler`, `PrayerNotifier`, `NoorScreens`, `PrayerDisplay`, `SmartToolsRepository`, `WidgetHost`, `WidgetBinder`, `BatteryStatus`, `NextAlarm` |
| `core:search` | Smart Search beyond the apps: one engine over a Hilt set of sources (calculator, app shortcuts, the phone's settings, contacts, files), each of which the user can turn off. | `SearchEngine`, `SearchProvider`, `SearchResult`, `BilingualIndex`, `ContactsDirectory`, `FileIndex`, `SearchFolders` |
| `core:testing` | Fakes for every repository, a main-dispatcher rule and flow helpers. | `FakeAppsRepository`, `FakeHomeLayoutRepository`, … |
| `feature:home` | The home surface: Today page, app pages, dock, folders, drag-and-drop editing, home gestures, page overview, sheets (prayer, folder, customise). | `HomeRoute`, `HomeScreen`, `HomeViewModel`, `HomeArrangement`, `HomeDropResolver`, `HomeGestureTracker`, `HomeGestureInput`, `PageOverview` |
| `feature:appdrawer` | App Library: categories, A–Z list, search (app matches plus every other source's sections), search history. | `AppLibraryRoute`, `AppLibraryViewModel`, `AppSearch`, `SearchLayout`, `SearchResultsGrid` |
| `feature:settings` | All settings pages (appearance, home, gestures, search, prayer and location, prayer alerts, privacy, performance, about and licences), and the search source for NOOR's own settings. | `SettingsRoute`, `SettingsViewModel`, `GesturesPage`, `PrayerAlertsPage`, `LicensesPage`, `NoorSettingsSearchProvider` |
| `feature:islamic` | The Islamic Center: hub, prayer times, Quran index and reader, adhkar, tasbih, Hijri calendar, Qibla compass, night screen; and the search source for its tools, adhkar chapters and ayahs. | `IslamicRoute`, `IslamicDestinations`, `IslamicViewModel`, `QuranViewModel`, `IslamicSearchProvider` |
| `feature:widgets` | Smart Tools: the widget panel beside the home pages, NOOR's six widgets, other apps' widgets in `AndroidView`, the gallery, and arranging (drag, menu, TalkBack actions). | `SmartToolsRoute`, `SmartToolsScreen`, `SmartToolsViewModel`, `WidgetStack`, `NoorWidgets`, `WidgetGallery`, `WidgetDestinations` |

Build logic lives in `build-logic/convention`: one convention plugin per module kind (application,
library, compose, feature, Hilt, Room, JVM). Versions live in `gradle/libs.versions.toml`.

### Modules planned by phase

These follow the module list in the NOOR Design Book. Each is created when its phase starts, not
before (an empty module is a fake feature).

| Phase | Module |
|---|---|
| 3 ✅ | `core:search`, not `feature:search`: search lives inside the App Library, and `feature:settings` adds NOOR's settings as a source. Features never depend on each other, so the engine is a core module both use |
| 4 ✅ | no new module. The gesture engine lives in `feature:home`, beside the surface it reads; gesture settings in `feature:settings`; the optional accessibility service in `app`, because it needs a manifest entry, behind `GestureService` in `core:data` |
| 5 ✅ | `feature:islamic` (the Islamic Center's screens). The texts and their parsing live in `core:islamic` and `core:data`, so the App Library's search can read them too; prayer-alert settings live in `feature:settings`, and the alarm and notification in `core:data` |
| 6 ✅ | `feature:widgets` (Smart Tools). The AppWidgetHost and the widget list live in `core:data` (`WidgetHost`, `SmartToolsRepository`), so the app module's `AddWidgetActivity` and the panel share them; the prayer display rules moved from `feature:home` to `core:data` (`PrayerDisplay`), so the home and the prayer widget agree |
| 7 | `feature:ai` (provider abstraction, user-supplied keys, explicit consent) |
| 8 | `feature:controlcenter` (Settings panels, flashlight, official intents) |
| 9 | `feature:privacy` (BiometricPrompt for NOOR's protected features) |

## 3. Layers inside a feature

```
Composable screen  ←  StateFlow<UiState>  ←  ViewModel  ←  Repository (interface)  ←  Room / DataStore / Android services
        │                                       ▲
        └──────── user intent (callback) ───────┘
```

* **Route vs Screen.** `HomeRoute` is stateful: it collects state, owns sheets and menus, and turns
  one-shot events into toasts. `HomeScreen` is stateless: it gets `HomeUiState` and callbacks, so
  tests and screenshots render it directly.
* **State.** Each ViewModel exposes one immutable `UiState` through `StateFlow` (`stateIn`,
  `WhileSubscribed(5 s)`). One-shot events (dock full, launch failed) use a `Channel`-backed flow.
* **Intents.** User actions are plain ViewModel functions (`arrange`, `merge`, `hide`, …) that
  launch a coroutine on `viewModelScope` and call a repository.

## 4. Data and persistence

### Room — `noor.db`, schema version 2

| Table | Used by | Phase |
|---|---|---|
| `launcher_items` | Home pages, dock and folders (one row per item: container, page, position, type, app key, folder title) | 1 ✅ |
| `app_usage`, `launch_events` | Recent apps and on-device suggestions (launches made from NOOR only, last 28 days) | 1 ✅ |
| `hidden_apps` | Apps hidden from NOOR | 1 ✅ |
| `app_overrides` | Per-app category choice, one row per package, set from the app's menu in the App Library (`AppCategoryOverrides`, applied by `AppsRepository`) | 3 ✅ |
| `search_history` | Recent App Library searches (can be turned off and cleared) | 1 ✅ |
| `locked_apps` | Reserved for Phase 9 | 9 |
| `quran_progress`, `quran_bookmarks`, `tasbih_counters` | Where the reader stopped, ayah bookmarks, and each tasbih phrase's count, target and total (`QuranRepository`, `TasbihRepository`) | 5 ✅ |
| `tasks` | Reserved for Phase 11 | 11 |
| `smart_tools` | Smart Tools, one row per widget in the user's order: NOOR's by kind, an app's by its `appWidgetId` (unique), provider and user profile; each with its size (`SmartToolsRepository`) | 6 ✅ (v2) |
| `first_run` | First-run steps this database has had (the default dock, Smart Tools' first widgets), one row each (`FirstRunDao`) | 6 ✅ (v2) |

The reserved tables are empty and unused until their phase. They were in v1 so that the first
public schema needed no migration for them. The exported schema JSON for each version is in
`core/database/schemas/`.

**Migrations.** v1 → v2 is a Room `AutoMigration` (it only adds the two tables) with a spec,
`NoorDatabase.From1To2`, that marks the default dock as done: a v1 database already had its first
run. `NoorDatabaseMigrationTest` builds a v1 database from the committed v1 schema, fills every
table, migrates it and checks every row and the v2 schema. There is no destructive fallback: a
migration that is missing fails the build's tests, not the user's data.

**First-run marks live in the database, not the settings.** A cloud backup brings the settings to a
new phone without the database; a mark kept in the settings would tell that phone it already had a
first run it never had (alpha06 did this with the dock, which stayed empty after a cloud restore).

### DataStore — `noor_settings.preferences_pb`

`SettingsDataSource` maps preference keys to the immutable `NoorSettings` tree (appearance, home,
gestures, prayer, privacy, performance). An unknown or corrupt value falls back to its default, so
a bad value can never crash the home screen.

### Backup

Cloud backup includes **settings only**. A user-started phone-to-phone transfer copies settings and
the database. Other apps' widgets cannot move: their ids belong to Android on the old phone, so
`SmartToolsRepository.reconcile()` drops them on the new one. Details are in
[BACKUP_RESTORE.md](BACKUP_RESTORE.md).

## 5. Key flows

### Installed apps

`LauncherAppsRepository` registers a `LauncherApps.Callback`. It updates its `StateFlow<List<LauncherApp>>`
when packages are added, removed, changed, made available or suspended, for every user profile
(work-profile apps get the system badge). Categories come from `AppCategorizer`: the developer's
declared `ApplicationInfo.category`, then well-known packages, then keywords. `PackageJanitor`
removes every trace of an uninstalled app: home and dock entries, folder entries and launch history.
Hidden-app choices are kept, so an app that is reinstalled stays hidden.

### Icons

`IconRepository` loads the icon with `LauncherApps.getActivityList(...).getIcon(density)`. It renders
adaptive icons with the chosen mask (squircle, circle, rounded square, teardrop or system), off the
main thread, into an `LruCache`. `AppIcon` shows a glass placeholder of the same size while the
bitmap loads, so the grid never jumps.

### Home layout and editing (Phase 1)

* The home is **Today page + app pages + dock**. App pages are the stored pages re-chunked by the
  capacity the screen measures (`columns × rows that fit`). That capacity is shared through
  `HomeGrid`, so "Add to Home" from the App Library fills pages the same way.
* **Drag and drop.**
  1. A long-press on an icon lifts it (`liftOnLongPress`).
  2. Pointer tracking moves to the root in `PointerEventPass.Initial`, so the drag survives the tile
     leaving composition when pages change.
  3. `HomeDropResolver` turns the finger position into a `DropTarget`: a page slot, a dock slot, or
     a merge onto another icon. It mirrors columns in RTL.
  4. After a short rest, `HomeArrangement.move` computes the complete new `Arrangement`. A full page
     passes its last item to the next page.
  5. Neighbours animate to their new slots with springs, or snap when reduced motion is on.
  6. On drop, the ViewModel calls `HomeLayoutRepository.arrange(pages, dock)`, which rewrites every
     position **in one Room transaction**.
  7. The UI shows the expected arrangement until the database emits it, so nothing flickers.
* **Folders.** Dropping an app on an app makes a folder at the target's place. The folder is named
  after the apps' shared category when they have one. Dropping on a folder adds the app. A folder
  left with one app turns back into that app, in place. Folders can be renamed (40 characters at
  most) and apps moved out next to the folder.
* **Accessibility.** In edit mode every icon has TalkBack actions: move earlier, move later and
  remove. Every drag operation therefore has a non-drag alternative.

### Gestures (Phase 4)

```
touch on the home surface (HomeGestureInput, outside everything else on Home)
  Initial pass ─► HomeGestureTracker sees the event first; a second finger is claimed (consumed)
                  at once, so the pages never turn under a pinch
  children     ─► pager, icons, Today page scroll, tap detector: what they consume stays theirs
  Main pass    ─► the tracker learns whether a child took the touch; if none did, a vertical swipe
                  past the touch slop is claimed, so the tap detector underneath lets it go
  nested scroll ─► movement the pager could not use (at its first or last page) ─► the two edges
  last finger up ─► HomeGesture ─► GestureSettings.actionFor ─► HomeRoute carries it out
```

* **The tracker is pure Kotlin** (`HomeGestureTracker` in `HomeGestures.kt`), fed `TouchPoint`s with
  timestamps, so every rule has a unit test on synthetic traces (`HomeGestureTrackerTest`).
  `HomeGestureInput` only adapts real pointer events and nested-scroll leftovers to it.
* **Thresholds** (`GestureThresholds`, in dp at the screen's density): a swipe of 56 dp at any speed,
  or 24 dp lifting at 1000 dp/s; a pinch ends at 70 % of the starting span or less and at least 48 dp
  closer. Speed is measured over the last 50 ms.
* **System areas** come from `WindowInsets.systemGestures`. A sequence that starts in the top or
  bottom area is Android's entirely; one that starts in a side area may still be a vertical swipe,
  but never a sideways one (that is Back). Three or more fingers are never a NOOR gesture (XOS uses
  them for screenshots). A sequence Android cancels does nothing. In edit mode a sequence is still
  claimed, so a swipe is not taken for the tap that ends edit mode, but it never fires.
* **Taps, double taps and long presses** come from `detectTapGestures` inside it. An icon consumes its
  own down, so a long press on an icon opens its menu and never the empty-space action. Double tap
  is only listened for when it has an action, so single taps are not delayed otherwise.
* **Actions.** `HomeRoute` carries out NOOR's own (library, search, customise sheet, page overview,
  settings, an app: `HomeEvent.GestureAppMissing` if it is gone). The three system actions go
  through `HomeViewModel.performSystemAction` to `GestureService`: `SERVICE_OFF` opens the
  explanation sheet, `FAILED` shows a toast.
* **The gesture service.** `NoorGestureService` (app module) is an `AccessibilityService` with no event
  types and no window content. On connect it attaches to the `AccessibilityGestureService` singleton
  in `core:data`, whose `isOn` flow drives the settings page; `perform` maps the three actions to
  `performGlobalAction`; `turnOff` calls `disableSelf()`.
* **Settings.** `GestureSettings` lives in `NoorSettings` and is stored by action id
  (`launch:` + the flattened `AppKey` for an app). An id this version does not offer, such as the
  Control Center default alpha04 saved, reads back as the gesture's default.
* **Page overview.** Drawn at the outer level, above the pager and dock, opaque, and taking every touch;
  the home underneath is hidden from TalkBack while it is open. Moves use
  `HomeArrangement.movePage` and the same `arrange` transaction as drag and drop; deleting a page
  calls `HomeLayoutRepository.removeItems` (the apps stay installed). "Manage pages" in the customise
  sheet opens it without a pinch.

### Smart Tools (Phase 6)

```
edge swipe / customise sheet / any gesture ─► HomeRoute.onOpenSmartTools ─► HomeActivity lays SmartToolsRoute over the home
SmartToolsViewModel ◄─ SmartToolsRepository (Room) + PrayerRepository + QuranRepository + TasbihRepository
                    ◄─ HijriConverter + TimeSource + BatteryStatus + NextAlarm + AppsRepository
                    ◄─ WidgetHost (AppWidgetHost, HOST_ID 0x4E4F): providers, views, ids
gallery ─► NOOR widget: SmartToolsRepository.addNoor
        └► app widget: AddWidgetActivity ─► WidgetBinder: allocate id ─► bind (allowed before) or
           ACTION_APPWIDGET_BIND (Android's consent) ─► the widget's setup screen, if it has one ─► addApp
```

* **One column, four sizes.** `WidgetFrame` turns the window width (at most 480 dp, so landscape
  and large screens keep a phone-wide stack) into the four sizes; small widgets pair up side by side
  (`SmartToolsLayout.rows`). `WidgetStack` computes every widget's slot in pixels (`StackLayout`)
  and places each one at an offset that springs to its new slot, or follows the finger while it is
  dragged. Widgets are composed in a fixed order, so a drag never recomposes a hosted app widget;
  `WidgetStackLayoutTest` checks every slot and every drag step.
* **NOOR's widgets** are Compose cards drawn from the same repositories as the home and the Islamic
  Center, so they show the same prayer, Quran place and tasbih count. A tap opens what the widget
  shows (`WidgetDestinations` names the Islamic Center page or the settings page); the tasbih counts
  in place.
* **Other apps' widgets** are `AppWidgetHostView`s in `AndroidView`, sized to their frame with
  `updateAppWidgetSize`. They are told of updates only while Smart Tools is on screen
  (`startListening` in a `LifecycleStartEffect`). Android owns the widget ids:
  * a widget is added only after the id is bound and its setup screen, if any, has finished;
  * every way out (consent refused, setup abandoned or failing, the activity closed half way, the
    app removed) gives the id back (`deleteAppWidgetId`);
  * `reconcile()` runs when the panel opens and when the installed widgets change: a widget whose app
    is gone leaves the list, and an id Android holds for NOOR that no widget uses goes back.
* **The first run** seeds six NOOR widgets once per database (`first_run`), and not over widgets a
  device transfer brought.
* **Arranging** works by long-press drag, by the widget's menu (size, the app widget's own settings,
  remove), and by TalkBack custom actions (move up, move down, options, remove) on each widget.

### Prayer times

```
SettingsRepository (method, madhab, offsets, Hijri adjustment)
        +  LocationRepository (city list, one coarse fix on request, or manual coordinates)
        +  TimeSource (minute ticks, time-zone and date changes)
        →  PrayerRepository → PrayerState.Ready(today, tomorrow, next, hijri)
```

`PrayerTimesCalculator` wraps Adhan 1.2.1 (MIT). Times are calculated for the location's own IANA
time zone. `NextPrayerResolver` gives the next prayer and the countdown. After Isha, the home
shows **tomorrow's** timetable, including Jumuah on Friday. The Hijri date uses ICU's
`islamic-umalqura` calendar with the user's ±day adjustment. `MethodRecommender` suggests the
method most commonly used in the location's region. It is only a suggestion; the user chooses.

### Islamic Center (Phase 5)

```
assets/islamic/*.txt|xml|tsv  (bundled, byte-for-byte: QuranAssetsTest)
   → AndroidIslamicAssets → QuranRepository / AdhkarRepository (parsed once, off the main thread)
   + Room (progress, bookmarks, tasbih)  → IslamicViewModel, QuranViewModel … → IslamicRoute
```

* **One activity, many pages.** `IslamicActivity` hosts `IslamicRoute`, whose pages are named by
  stable ids (`IslamicDestinations`: `prayers`, `qibla`, `quran/2:255`, `adhkar/27`…). Home gestures,
  the prayer sheet, the icon's shortcuts, notifications and search all open a page by its id. A
  module below `app` that needs the activity (the notification) names it through `NoorScreens`;
  `DestinationsTest` checks those names against the real classes.
* **Texts are data, never code.** The reader shows the Uthmani text as it is; the Basmala heading
  and the end-of-ayah sign are presentation only (`QuranText.displayText`). Search reads the Simple
  Clean text through `ArabicText` folding and opens the ayah in the Uthmani text.
* **Sensors only while seen.** The compass registers its listeners in a `LifecycleStartEffect`, so
  leaving the page or the app stops them. The night screen keeps the screen on only while shown.

### Prayer alerts (Phase 5)

```
settings.prayer change, process start, BOOT_COMPLETED, TIME_SET, TIMEZONE_CHANGED, LOCALE_CHANGED,
MY_PACKAGE_REPLACED, SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
   → PrayerAlertScheduler.reschedule() → PrayerAlertPlanner.next() → ONE AlarmManager alarm
alarm → PrayerAlertReceiver → isTimely? → PrayerNotifier.show() → reschedule(after = alert)
```

* **One alarm.** Only the next alert is ever set; the same `PendingIntent` replaces it. It is exact
  (`setExactAndAllowWhileIdle`) when the user allowed "Alarms & reminders", otherwise inexact
  (`setAndAllowWhileIdle`): never early, possibly late. A late alarm shows only while it still means
  something (`PrayerAlertPlanner.isTimely`).
* **Receivers** get their dependencies through a Hilt `@EntryPoint` and finish with `goAsync()` on
  the application scope. The alarm's intent is explicit to NOOR's package and its receiver is not
  exported; the reschedule receiver listens only to protected system broadcasts.
* **Channels** ("Prayer time", high; "Before the prayer", default) are created at start and renamed
  on a language change. The user picks the sound in Android's channel settings.

### Search (Phase 3)

```
query ─┬─► AppSearch.rankedSearch(apps)                      (at once, on the main thread)
       └─► SearchEngine.search ─► enabled SearchProviders     (in parallel, on io)
                                   └► SearchSection per source, best first, cut to its limit
       ─► SearchLayout.arrange ─► blocks shown: calculator, apps, other sections
```

* **Sources** are `SearchProvider`s bound `@IntoSet` with Hilt, so a module adds its own:
  `core:search` binds the calculator, app shortcuts, the phone's settings, contacts and files, and
  `feature:settings` binds NOOR's settings. The engine searches only the sources the user left on
  (`SearchSettings`), all at once. A source that throws is logged and left out; the others still
  answer.
* **Ranking** is one scale for every source: `TextMatch` gives each name a `MatchRank` (exact,
  prefix, word prefix, all words, contains, related) on `ArabicText.normalize`d text. Names come in
  Arabic and English at once through `BilingualIndex`.
* **Order on screen.** Apps appear with the first letter, before the other sources answer; their
  previous sections stay while the next ones come, so nothing flickers away. A section leads the
  apps only when its best match is strictly better than the best app's; the calculator always leads.
  "Go" (`topHit()`) waits up to 400 ms for the current query's sections, then opens what is first.
* **Permissions and memory.** A provider never asks for a permission: without one it returns
  nothing. The settings screen asks for contacts only when the user turns that source on. Files are
  read through folders the user picked with the system folder picker (SAF, persisted read access).
  `prepare()` reads contacts and files ahead when the library opens; `release()` drops them when the
  source is turned off, even if a read was under way. Nothing a source reads is written to disk.
* **Bidi.** Phone numbers and calculator values are wrapped in Unicode isolates (`BidiText.ltr`),
  so an Arabic layout shows "-5" and "+20 100…", not "5-" and "…100 20+".

### Default home

`DefaultHomeManager` asks `RoleManager` whether NOOR holds `ROLE_HOME`. It requests the role through
the system dialog (`createRequestRoleIntent`) and falls back to the system Home settings screen.
The state is refreshed on every resume, because the user can change it outside NOOR.

## 6. Threading and performance

* Dispatchers are injected (`@IoDispatcher`, `@DefaultDispatcher`), never hard-coded, so tests run
  on a test dispatcher.
* The home's clock ticks once a minute (aligned to the minute), not every second.
* The dynamic wallpaper is static by default. The optional animation is off in Battery Saver and
  when "Reduce motion" is on.
* `NoorMotion(reduced = true)` turns every animation spec into an instant snap. It is forced on in
  Battery Saver and when system animations are off.
* Refresh rate: **System** (default) leaves it to XOS. **Smooth** asks for the highest mode (up to
  144 Hz on the HOT 60 Pro) while NOOR is in front. **Battery** asks for 60 Hz. This uses
  `preferredDisplayModeId` only; the system decides.
* `profileinstaller` lets the Baseline Profiles shipped inside AndroidX/Compose be compiled on
  sideloaded installs. NOOR's own Baseline Profile is a Phase 10 task, and needs the real device.

## 7. Dependency injection

Hilt. The modules are `CommonBindingsModule`, `CoroutinesModule` (core:common), `DatabaseModule`
(core:database), `DataStoreModule` (core:datastore), `DataModule` (core:data, which binds every
repository interface to its implementation) and `SearchModule` (core:search, which binds the search
sources into a set; `feature:settings` and `feature:islamic` add one each). `WidgetHostModule`
(core:data) binds the real `AppWidgetHost` wrapper on its own, so tests replace it with
`FakeWidgetHost`, which plays Android's widget service. Broadcast receivers use a Hilt
`@EntryPoint`. ViewModels use `@HiltViewModel`.

## 8. Rules enforced in review

* Interface colours come only from `NoorColors` (semantic tokens over `NoorPalette`). The one
  exception is the wallpaper artwork: the sky gradient stops of each time of day live with the
  scene in `NoorDynamicWallpaper.kt`, in the same module.
* Spacing, radii and standard sizes come from `NoorDimens.kt`. Small geometry that belongs to one
  component (a badge offset, a stroke width) may stay in that component.
* Every user-visible string is in `strings.xml`, in Arabic (`values/`) and English (`values-en/`).
* Every interactive element has a TalkBack label and a touch target of at least 48 dp.
* No button that does nothing. A feature that isn't built is not shown.
* No secrets in source or resources. Release signing comes from `keystore.properties` or
  environment variables, both outside git.
