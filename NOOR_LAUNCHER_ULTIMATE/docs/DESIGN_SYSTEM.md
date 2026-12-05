# NOOR Design System

> **بالعربية:** هوية نور: بساطة وأناقة بنكهة أبل، وذكاء أندرويد، وهوية إسلامية، وواجهة زرقاء
> مستقبلية هادئة. كل القيم البصرية (الألوان، الخطوط، المسافات، الزوايا، الحركة) معرّفة مرة واحدة
> في وحدة `core:designsystem`. لتغيير أي قيمة في التطبيق كله عدّل ملفًا واحدًا (الجدول في القسم 13).
>
> منذ 1.0.0-alpha03 (المرحلة 2) تحرس هذا النظامَ اختباراتٌ آلية:
> - **التباين (WCAG 2.2):** كل لون نص يحقق 4.5:1 على كل سطح يمكن أن يقع عليه، في الثيمين ولونَي
>   الرموز الإسلامية، وفوق سماء نور في كل أوقات اليوم (القسم 3).
> - **منع القيم الخام:** لا لون ولا حجم خط ولا شكل ولا حركة خارج نظام التصميم (القسم 12).
> - **كتالوج المكونات:** شاشة للمطوّر تعرض كل رمز ومكوّن بحالاته، واختبار يفشل إن نقص منها شيء (القسم 11).
>
> **منذ 1.1.0 (واجهة بنكهة أبل):** عنوان iOS الكبير الذي ينطوي في الشريط مع التمرير، ولمسة تضيء بهدوء بدل
> تموّج Material، ومفتاح مرسوم كمفتاح iOS، وأداة اختيار مقسّمة، وتنبيهات تأكيد بأسلوب iOS، وانتقال واحد بين
> الصفحات، وإعداد اهتزاز يسري على نور كلها (القسم 15).
>
> **منذ 2.0.0 (Luminous Quiet):** هدوء بدل الزينة: شريط سفلي عائم واحد (`NoorDock`)، ورقائق مدمجة (`NoorChip`)،
> وزجاج بلا إطار إلا للأسطح العائمة، وعناوين بمقاس `headline`، وانتقال بتلاشٍ وانزياح قصير، ولا حركة تتكرر للزينة،
> والذهبي للمقدّس وحده (القسم 16).

## 1. Brand foundation (from the starter project and the Design Book)

- Midnight Navy: #071426
- Electric Blue: #1677FF
- Neon Cyan: #36D9FF
- Pearl White: #F4F8FF
- Secondary: #A7B8CF

Visual principles:
- restrained glass surfaces
- consistent rounded corners
- subtle glow only for focus/active states
- Arabic RTL first, English LTR supported
- accessible contrast and scalable typography
- motion should be optional and battery-aware

Added in 1.0.0-alpha02:
- **Sacred Gold** `#E3B45F` (deep `#B9852E`) is used for Islamic glyphs only: the crescent, the
  next-prayer mark and the app icon. It comes from the Design Book mockups. Users who want a fully
  blue interface can switch it to Neon Cyan (Settings → Appearance → Islamic symbols colour).
- NOOR does not copy another launcher's look. Its signature is a night-blue sky that follows the
  prayer day, eight-pointed-star details, continuous corners and calm glass.

Added in 1.0.0-alpha03 (Phase 2):
- **Contrast tones.** Four brand-derived tones and one deeper danger red exist only so text reaches
  4.5:1. Each keeps the hue of its source and moves lightness just enough
  ([section 3](#3-contrast-wcag-22)):

  | Tone | Hex | Derived from | Why |
  |---|---|---|---|
  | `ElectricBlueDeep` | `#0060E6` | Electric Blue | Pearl text on Electric Blue is only 3.85:1. Buttons, switches and selection use the deeper blue (5.17:1) |
  | `SacredGoldInk` | `#876122` | Sacred Gold | Gold text on pearl in the light theme (4.69:1 at worst) |
  | `SecondaryTextDim` | `#9AABC2` | Secondary | Third text level on dark glass over the brightest sky |
  | `SlateTextSoft` | `#5B6B82` | Slate | Third text level on light surfaces |
  | `DangerDeep` | `#C81E35` | Danger | Destructive text in the light theme |

- The five brand colours themselves are unchanged and still on screen. Electric Blue tints the sky
  glow, the cyan-accent wash and the app icon glow. Neon Cyan is the dark theme's focus and active
  colour. Pearl, Secondary and Midnight Navy are the dark theme's text and background.

## 2. Colour

Raw palette: `NoorPalette` in `core/designsystem/.../theme/NoorColors.kt`. Components never read the
palette; they read **semantic** tokens from `Noor.colors` (enforced by `DesignTokenGuardTest`).

| Token | Dark (default) | Light | Use |
|---|---|---|---|
| `background` | Midnight Navy `#071426` | Pearl White `#F4F8FF` | Window background |
| `backgroundTop` / `backgroundBottom` | `#0B1E3A` / `#040B16` | `#F4F8FF` / `#E4ECF8` | Vertical background gradient |
| `sheet` | `#0B1B33` | `#F4F8FF` | Bottom sheets |
| `glassBody` | Navy Raised `#0D2140` @ 72 % | White @ 40 % | Frosted base under glass |
| `glass` / `glassStrong` | Pearl @ 8 % / 13 % | White @ 72 % / 88 % | Glass sheen |
| `glassBorderTop` / `glassBorderBottom` | Pearl @ 22 % / 5 % | White / Navy @ 8 % | Light-catching hairline |
| `textPrimary` | Pearl White | Midnight Navy | Main text |
| `textSecondary` | Secondary `#A7B8CF` | Slate `#4E5F78` | Supporting text |
| `textTertiary` | `#9AABC2` | `#5B6B82` | Captions, hints, disabled rows |
| `accent` / `onAccent` | `#0060E6` / Pearl | `#0060E6` / Pearl | Primary buttons, switches, selection |
| `accentGlow` | Neon Cyan | `#0060E6` | Focus, edit-mode halo, active states, row icons |
| `islamic` / `islamicDeep` | Sacred Gold / Gold Deep | Gold Ink `#876122` / Gold Deep | Islamic glyphs and the prayer card's wash |
| `danger` / `onDanger` | `#FF5A6E` / Midnight Navy | `#C81E35` / Pearl | Destructive actions only (uninstall, clear) |
| `scrim` | Navy Deep @ 72 % | Navy @ 45 % | Behind sheets |
| `divider` | Pearl @ 8 % | Navy @ 8 % | Hairlines |
| `switchTrackOff` | Pearl @ 16 % | Navy @ 10 % | A switch's track while off |
| `switchThumbRim` | Navy Deep @ 28 % | Slate `#4E5F78` | The ring round an off switch's thumb, so it reads at 3:1 on a light track |
| `pressHighlight` | Pearl @ 10 % | Navy @ 7 % | The highlight over what the finger presses (§15) |
| `track` | Pearl @ 16 % | Navy @ 12 % | The empty part of a track: the prayer timeline on the home (§16) |
| `night` / `nightText` / `nightTextDim` | Black `#000000` / Amber `#C9A46A` / Amber Dim `#9C8156` | the same | The night screen only: true black, so an AMOLED pixel showing it is off, and a dim warm amber with no blue |

With the cyan Islamic accent, `islamic` / `islamicDeep` are Neon Cyan / Electric Blue (dark) and
`#0060E6` for both (light). Every swatch, with its hex and alpha, is on the catalog's colour page
(`core/designsystem/src/test/screenshots/catalog_colours_dark.png` and `_light.png`).

Rules:
- Glow (`accentGlow`) only marks focus, selection, the next prayer or edit mode. It is never
  decoration.
- `danger` is never used for anything that isn't destructive. As text it appears only on sheets
  (flat surfaces, measured at 4.5:1). On glass it is only an icon tint (measured at 3:1).
- Text goes on normal glass. Strong glass (`glassStrong`) carries icons and pressed states; over the
  sky its text contrast is not guaranteed.
- A token with its alpha changed in feature code is no longer the measured colour. Don't do it for
  text. The edit-mode halo is the one decorative exception.

## 3. Contrast (WCAG 2.2)

`ContrastTest` (core:designsystem) computes WCAG 2.2 contrast in sRGB, exactly as the screen
composites the layers. It checks all four colour schemes (dark and light, gold and cyan accent).
Its maths is pinned to published reference values (21:1, 1:1, `#767676` on white = 4.54:1).

**The bar.** NOOR asks more than WCAG AA:
- every text colour reaches **4.5:1**, even large text (where AA allows 3:1);
- icons, switch tracks and outlines, and page dots reach **3:1**.

**What is measured.** For each text token (`textPrimary`, `textSecondary`, `textTertiary`, `islamic`,
`accentGlow`), the test takes the lowest ratio over every surface that text can sit on:
- the flat surfaces (`background`, its gradient ends, `sheet`), bare and under plain or strong glass;
- a glass card, with and without the Islamic wash, at its top and bottom edge, over each flat
  surface;
- in the dark theme, the home sky down the middle of the screen (0–80 % of the height) for all
  five sky moods (dawn, day, golden hour, dusk and night), the halo next to the moon, and a glass
  card over each of those points.

Labels on filled colours are checked too: `onAccent` on `accent`, `onDanger` on `danger`, and the
Material on-colour pairs. The night screen's amber is checked on its black: `nightText` 9.00:1 and
`nightTextDim` 5.69:1.

**Results.** These are the lowest ratios. The full report is written to
`core/designsystem/build/reports/contrast/contrast.md` on every test run.

| Text colour | Dark · gold | Dark · cyan | Light · gold | Light · cyan |
|---|---|---|---|---|
| `textPrimary` | 10.13 | 10.21 | 15.52 | 15.52 |
| `textSecondary` | 5.34 | 5.39 | 5.46 | 5.46 |
| `textTertiary` | 4.61 | 4.65 | 4.56 | 4.56 |
| `islamic` | 5.63 | 6.49 | 4.69 | 4.63 |
| `accentGlow` | 6.43 | 6.49 | 4.63 | 4.63 |
| `danger` (flat surfaces) | 5.50 | 5.50 | 4.78 | 4.78 |
| `onAccent` on `accent` | 5.17 | 5.17 | 5.17 | 5.17 |

Where it is tightest:
- **Dark:** an Islamic-wash glass card at the brightest point of the dawn sky.
- **Light:** the bottom of the background gradient (`#E4ECF8`).

**Not covered by the numbers:**
- Text drawn straight on the **user's own photo wallpaper**: a photo can be any colour
  ([section 8](#8-the-users-own-wallpaper)).
- **Disabled controls.** WCAG exempts them. NOOR still draws disabled rows in `textTertiary`, which
  meets 4.5:1.

## 4. Typography

One family for the interface, Arabic and Latin: **IBM Plex Sans Arabic** (SIL OFL 1.1), in Light, Regular, Medium
and SemiBold, bundled offline. Arabic needs about 1.45× line height. Numbers use tabular figures,
so the clock and countdowns don't shift.

| Token | Size / line (sp) | Weight | Use |
|---|---|---|---|
| `clock` | 84 / 92 | Light, tnum, −0.02 em | Home clock |
| `display` | 34 / 44 | Light | Large headings |
| `headline` | 26 / 36 | SemiBold | Page titles |
| `title` | 20 / 28 | Medium | Sheet titles |
| `titleSmall` | 17 / 24 | Medium | Card titles, list rows |
| `body` | 15 / 23 | Regular | Body text |
| `bodySmall` | 13 / 19 | Regular | Secondary text |
| `label` | 12 / 16 | Medium | App labels |
| `caption` | 11 / 15 | Regular | Footnotes |
| `number` | 22 / 28 | Medium, tnum | Prayer times, counters |
| `numberSmall` | 13 / 18 | Medium, tnum | Small figures in a row: the prayer timeline's times (§16) |
| `quran` | 25 / 54 | Amiri Quran | The Quran reader's text |
| `quranHeading` | 30 / 56 | Amiri Quran | Surah names and the Basmala heading in the reader |
| `dhikr` | 21 / 44 | Amiri Quran | Adhkar and tasbih phrases |
| `nightClock` | 96 / 104 | Light, tnum, −0.03 em | The night screen's clock: large and thin, so it lights few pixels |

**The Quran's own typeface.** The Quran and the adhkar are set in **Amiri Quran** (SIL OFL 1.1),
made for the Mushaf: it draws the Uthmani script's marks and the end-of-ayah ornament (U+06DD) with
the ayah number inside it. The generous line height leaves room for the marks above and below. The
reader's text size goes from 80 % to 175 % (its text-size control), on top of the system font
size.

Numerals: Western (0123) by default, or Eastern Arabic (٠١٢٣) in Settings → Appearance. Every
number in NOOR goes through `NoorFormat`/`Numerals`, so the choice applies everywhere.

**Scaling.** All sizes are in `sp`, so they follow the system font size. Since 1.0.0-alpha03, screens
are rendered and reviewed at these settings ([TESTING.md](TESTING.md)):
- font size 130 % and 200 % (Android 15's maximum);
- display size enlarged to a 360 dp window;
- English.

Rules that came out of that review:
- **The Today page scrolls only when its content overflows** (very large text). At normal sizes it
  does not scroll, so swiping up for the library and down for search still works there.
- **Grid cells grow with the label's line height**, so app names are never clipped vertically.
  Long names end with an ellipsis.
- A row's text never runs into its switch, chevron or check mark: there is always a gap.
- **Centred text is centred on every line and balanced** (`EmptyState`): when a message wraps, its
  last line neither hangs to one edge nor holds a single word.

## 5. Spacing, radii and sizes (`NoorDimens.kt`)

| Spacing | xxs | xs | sm | md | lg | xl | xxl | xxxl | screen margin |
|---|---|---|---|---|---|---|---|---|---|
| dp | 2 | 4 | 8 | 12 | 16 | 20 | 24 | 32 | 20 |

| Radius | sm | md | lg | xl | pill |
|---|---|---|---|---|---|
| dp | 12 | 18 | 24 | 32 | 50 % |

| Size | dp |
|---|---|
| App icon | 56 (scaled 70–130 % by the user) |
| Dock icon | 52 (2.0; was 54) |
| Dock height | 76 (2.0; was 84) |
| Touch target (minimum) | 48 |
| Search bar height | 52 |
| Glyph | 24 (small 18) |

### Widget sizes (Smart Tools, `WidgetFrame` in `core:model`)

Every widget in Smart Tools, NOOR's or another app's, takes one of four sizes, so the stack keeps
one rhythm, as on iOS. The stack is the window less 16 dp on each side (never wider than 448 dp, for
landscape and large screens), with 16 dp between widgets. On the HOT 60 Pro (408 dp wide):

| Size | Shape | dp on the HOT 60 Pro |
|---|---|---|
| Small | square, half the stack less half a gap; two sit side by side | 180 × 180 |
| Slim | full width, half a small one less half a gap (other apps' one-row widgets only) | 376 × 82 |
| Medium | full width, as tall as a small one | 376 × 180 |
| Large | full width, two small ones and the gap between them | 376 × 376 |

An app's widget is offered only the sizes its app says it fits; one bigger than all of them gets
Large and lays itself out as well as it can.

## 6. Shape

- **Continuous corners.** `ContinuousRoundedShape` makes corners whose curvature eases into the
  straight edges ("corner smoothing" 0.6) instead of the abrupt join of a circular arc.
  `NoorShapes.small/medium/large/extraLarge` use radii sm–xl. Material components get matching
  corner-based shapes.
- **Sheets.** `NoorShapes.sheet` rounds the top corners at 32 dp. It is used by every bottom
  sheet (`NoorBottomSheet`).
- **App icon masks** (the user's choice): squircle (default), circle, rounded square, teardrop, or
  the phone's own shape.
  - The picker draws each choice with `IconMaskShape`: the same geometry the icons are cut with,
    not a look-alike. Like the icons, the masks don't mirror in right-to-left.
  - The phone's own shape can't be known in advance, so it is shown as a neutral rounded square.

## 7. Glass

`Modifier.glass()` / `GlassSurface` is built from cheap layers, with **no real-time blur**:

1. a frosted navy body (`glassBody`),
2. a top-lit vertical sheen (`glass`, or `glassStrong` for strong glass), full at the top and 55 %
   at the bottom,
3. on the prayer card only, a faint Islamic wash (`islamicDeep` at 8 % at the top, fading to 2 %),

plus, on **floating** surfaces only (`glass(floating = true)`: the dock, the home search pill and NOOR AI's
composer), a 1 dp gradient hairline border (`glassBorderTop → glassBorderBottom`). Since 2.0 all other
glass is tonal, with no outline, so the edge marks what floats.

A `RenderEffect` backdrop blur would re-render every frame and cost battery on a 144 Hz panel.
Depth comes from layering instead. This follows the brief's rule against heavy effects.

Panels laid over the home (Smart Tools, the Control Center) therefore sit on NOOR's sky drawn
**opaque**, with a soft light from the top: glass over a see-through veil would leave the home's
clock and icons as ghosts behind it, which only a blur could hide.

`ContrastTest` measures text on every layer combination above (section 3). It reads the layer
recipe from `GlassLayers`, the same object the drawing code uses, so the numbers can't drift from
what is drawn.

## 8. The user's own wallpaper

Settings → Appearance → Wallpaper → the system wallpaper replaces NOOR's sky with the user's photo.
A photo can be any colour, so NOOR cannot promise a contrast number there. It does the cheap things
that help most, and only in this mode (`WallpaperLegibility.kt`):

- **Solid cards.** The prayer and suggestion cards get an opaque navy body, so text on them keeps
  its measured contrast whatever the photo is. `ContrastTest` checks the cards over white, black,
  grey, gold and cyan photos.
- **A scrim.** It is darker behind the clock and date at the top and behind the dock at the
  bottom, and light in the middle so the photo still shows.
- **A soft shadow** under text drawn straight on the photo: the clock, the dates and the app labels.
- **White supporting text.** Grey-blue secondary text straight on a photo becomes white.

On NOOR's own sky none of this is applied, because the sky's colours are known and measured.
Screenshot: `app/src/test/screenshots/home_photo_wallpaper_ar.png` (a bright photo, the hard case).

## 9. Motion (`NoorMotion.kt`)

| Spec | Value | Use |
|---|---|---|
| `quick` | 140 ms, ease-out-quint | Small state changes, fades out |
| `standard` | 240 ms, ease-out-quint | Most transitions |
| `emphasized` | 360 ms, ease-in-out-cubic | App Library opening |
| `gentleSpring` | no bounce, medium-low stiffness | Positions, page turns |
| `bouncySpring` | damping 0.82, medium stiffness | Icons settling after a drop |
| `settle` | damping 0.82, medium-low stiffness | Icons gliding to new places while editing |
| `responsive` | no bounce, medium stiffness | An icon lifting under the finger, or growing over a drop target |
| `release` | 260 ms, ease-out-quint | The press highlight fading once the finger lifts |
| `press` | 100 ms, ease-out-quint | A card or button giving under the finger, to 98 % (2.0) |
| `pageEnter` / `pageExit` | 220 ms / 180 ms, ease-out-quint | A page arriving in a stack and the page it covers leaving (2.0) |

Since 2.0 there is **no looping spec**: `pulse` (1400 ms, reversing) was removed, and
`CatalogCompletenessTest` would count a new one and fail, because nothing in NOOR moves for decoration.

**Reduced motion.** Reduce motion turns on when the user sets it, when Battery Saver is on, or when
system animations are off. Then:
- every spec becomes an instant snap;
- the twinkling stars (an opt-in setting, off by default) don't run at all;
- edit-mode icons and page turns jump instead of sliding.

Every animation in NOOR names one of these specs. A library default would ignore Reduce motion, so
`DesignTokenGuardTest` fails on an animation call that doesn't pass one.

Edit mode in NOOR is a soft, steady cyan **halo** around each icon (it pulsed until 2.0), with a minus badge. It does not use
the jiggling icons of other platforms.

## 10. Iconography and imagery

- **NoorIcons**: 90 glyphs drawn in code on a 24 dp grid with 1.75 dp rounded strokes (search, mic,
  Quran, Qibla, tasbih, mosque, crescent, eight-pointed star, …). There is no icon font and no
  extended Material icon library. Glyphs are tinted by the caller. All 90 are on the catalog's icon
  page, and `CatalogCompletenessTest` fails if one is missing. Added:
  - in 1.0.0-alpha04 for search results: Person, Phone, Message, Document, Calculator, Image, Play,
    Bolt (app shortcuts) and Copy;
  - in 1.0.0-alpha06 for the Islamic Center: BellOff, BookmarkFilled, Share and TextSize;
  - in 1.0.0-alpha07 for Smart Tools: Widgets (two small tiles over a wide one, as the stack lays
    them out) and Battery;
  - in 1.0.0-alpha08 for NOOR AI: Send, Stop, Attach, Key and Compose (a new conversation); and for
    the alarms: Alarm, Sunrise (Fajr) and Briefcase (work);
  - in 1.0.0-alpha09 for the Control Center: fifteen glyphs, among them Wi-Fi, Bluetooth, Airplane,
    mobile data, dark mode, rotation lock, Battery Saver, the media controls and the arrow that marks
    what opens Android;
  - in 1.0.0-alpha10 for NOOR's lock: Fingerprint (ridges around a core, as Android's own prompt
    shows) and Backspace (the PIN pad's delete key, mirrored in Arabic as the text it deletes runs);
  - in 1.0.0-alpha12 for NOOR's spaces: Car (driving mode and the car's own app), Navigation (the
    maps button, an arrowhead as navigation apps draw the user) and Checklist (the tasks: two ticked
    lines and an open one, mirrored in Arabic so the ticks sit at the start of the line).
- **App icon**: the Arabic letter ن (noon) drawn as a gold crescent bowl, with an eight-pointed star
  as its dot, on a Midnight Navy field with a soft Electric Blue glow. It is an adaptive icon, with a
  monochrome layer for Android 13+ themed icons. A 512 px render is in
  `app/src/test/screenshots/app_icon_512.png`.
- **Dynamic wallpaper** (`NoorDynamicWallpaper`):
  - The sky has five moods that follow the prayer day: dawn, day, golden hour, dusk and night.
  - The moon is drawn in its real phase, as seen from the northern hemisphere.
  - A mosque skyline sits at the bottom, with warm window light at night.
  - Static layers are cached.
  - The optional twinkle runs at about 12 fps, only while NOOR is in front, and never in Battery
    Saver.
  - The user can switch to the system wallpaper instead ([section 8](#8-the-users-own-wallpaper)).
  - A screen drawn over the sky (the alarm's ring screen) starts its content below
    `NoorSky.moonBottom(width, height)`, so a clock never covers the moon at any screen size.
- **NOOR AI's light** (`NoorOrb`): a sphere of NOOR's blues with an eight-pointed star of two
  squares turning inside it. It breathes while idle, grows with the voice while it listens, and its
  star turns faster with a ring running round it while it thinks or writes. With Reduce Motion or
  Battery Saver, and on a widget, it holds still: a full ring shows thinking and writing.
  `NoorVoiceWave` is the voice as NOOR AI hears it: five bars that rise with its level, the middle
  ones most.

## 11. Component catalog

Every token and component on one scrolling page, in the current theme. It lives in
`core/designsystem/src/debug/.../catalog/NoorCatalog.kt`, so it is **in debug builds only** and
never in the release APK.

- **On the phone** (debug build), start it with
  `adb shell am start -n com.noor.launcher.debug/com.noor.launcher.catalog.CatalogActivity`.
  Switches at the top change the theme, the Islamic accent and the components' direction.
- **What it shows:**
  - colours (semantic and raw palette, with hex and alpha);
  - the type scale with Arabic and Latin samples;
  - `NoorTopBar` large, folded and inline;
  - buttons, rows and switches in every state, including disabled, with `ButtonRow` (a row that
    acts where it is, such as "Test key") and `NoorSwitch` on a card, off and on;
  - `NoorSegmentedControl`, and since 2.0 `NoorChip`: chips as one choice of a group and as actions;
  - the pickers the alarms are set with: `NoorTimeWheel` (hours and minutes always left to right, as
    clocks are), `WeekdayPicker`, `StepperRow`, `ChipsRow` and `HoldToConfirmButton`, which acts only
    when held and takes a double tap with TalkBack;
  - glass on the page and on the home sky, floating glass, and `NoorDock` at rest and as a drop target;
  - NOOR AI's `NoorOrb` in its four states and `NoorVoiceWave` at three levels, held still;
  - shapes, the page indicator and the empty state (shape tiles are 104 dp tall, so no corner is
    clamped and large, extraLarge and pill look like themselves);
  - spacing, radii and sizes;
  - every motion curve, run by the Play button (nothing animates until then,
    so the page is still while it is read);
  - all 90 icons.
- **Live controls.** Toggles toggle, choices select, and every button reports its tap.
- **Labels and components.** The catalog's labels are English and always left-to-right. The
  components are shown right-to-left by default, as NOOR ships.
- **Screenshots**, one per section: `core/designsystem/src/test/screenshots/catalog_*.png`. All
  sections are in dark; colours, controls and surfaces are also in light.
- **`CatalogCompletenessTest`** reads the design system's own declarations: every colour, palette
  tone, type style, spacing, radius, size, shape, motion spec and icon. It fails if the catalog is
  missing one, or shows it under the wrong name.
- **`CatalogFitsTest`** (since 1.1.0) lays each section out on the screen its screenshot is taken on,
  scrolling, and fails if there is anywhere to scroll to. The screenshots lay a section out on a screen of
  fixed height, so a section that outgrew its screen would have its last components squeezed to nothing
  and the picture would still look finished. When a section grows, give it a taller screen in
  `CatalogScreenshotTest`.

## 12. Guard rails (`DesignTokenGuardTest`)

The test reads the Kotlin sources of every module except core:designsystem (main and debug, not
tests). It fails on any of these:

| Rule | Fails on | Instead |
|---|---|---|
| Colour literal | `Color(0x…)`, `Color.White` and the other named colours, `colorResource`, `android.graphics.Color.rgb/argb/parseColor` | a `Noor.colors` token (`Color.Transparent` is fine) |
| Palette read | `NoorPalette.…` | a `Noor.colors` token |
| Material theme read | `MaterialTheme.colorScheme/typography/shapes` | `Noor.colors`, `Noor.type`, `NoorShapes` |
| Text size | `15.sp`, `0.02.em`, `TextUnit(…)` | a `Noor.type` style |
| Font | `FontFamily(…)`, `Font(R.font…)`, `Typeface` | a `Noor.type` style |
| Shape | `RoundedCornerShape(…)`, `CircleShape`, `CutCornerShape(…)`, `ContinuousRoundedShape(…)` | a `NoorShapes` token |
| Animation spec | `tween`, `spring`, `keyframes`, `repeatable`, `snap` | a `Noor.motion` spec |
| Default motion | an `animate…`, `AnimatedVisibility`, `fadeIn/slideIn…` or `animateScrollTo…` call without a `Noor.motion` spec | pass the spec (a variable holding one is named `…Motion`) |

- **Exceptions.** A real exception goes in the test's `allowed` list, with its reason. Today the
  list is empty. An exception that no longer matches anything also fails the test.
- **The guard is tested too.** Its own tests check that it catches each kind of raw value and
  accepts normal token use. It was also run against planted violations (a colour, a shape and a
  default animation in a home screen file) to confirm it fails, with the file and line.

## 13. Where to change things

| To change | Edit |
|---|---|
| A brand colour | `NoorPalette` in `core/designsystem/.../theme/NoorColors.kt` |
| What a colour is used for | `noorDarkColors()` / `noorLightColors()` in the same file |
| The cyan Islamic accent | `noorColorsFor()` in `NoorTheme.kt` |
| Text sizes and weights | `NoorTypography` in `NoorType.kt` |
| Spacing, radii, icon and dock sizes | `NoorDimens.kt` |
| Corner smoothing, sheet corners | `NoorShapes.kt` |
| Animation durations, easing and springs | `NoorMotion.kt` |
| Glass recipe | `GlassLayers` in `component/Glass.kt` |
| Legibility over the user's photo | `wallpaper/WallpaperLegibility.kt` |
| Sky colours per time of day | `SkyPalette` in `wallpaper/NoorDynamicWallpaper.kt` |

After a colour change, run the tests: `ContrastTest` fails if a pair drops below its bar. After any
visual change, re-record and review the screenshots:

```bash
./gradlew :app:recordRoborazziDebug :core:designsystem:recordRoborazziDebug
```

The images are in `app/src/test/screenshots/` and `core/designsystem/src/test/screenshots/`.

## 14. RTL and accessibility

- **Languages.** Arabic is the default resource language (`values/`); English is `values-en/`.
  Layouts use start/end, never left/right. In RTL the first grid cell, the first dock slot and the
  page order start on the right, including drag-and-drop targets.
- **TalkBack.** Every interactive element has a TalkBack label (`contentDescription`,
  `onClickLabel`, role). Edit mode adds custom actions: move earlier, move later, remove.
- **Touch targets.** The minimum is 48 dp. One exception: the edit-mode remove badge is a 28 dp
  target, because a 48 dp one would cover the icon it belongs to. The same action is also a TalkBack
  action and an item in the icon's long-press menu.
- **Mixed scripts.** Search results mix Arabic and Latin names in one list. Each line of a result
  row hugs the start edge whatever its own script, so an English file name in an Arabic list still
  lines up with the Arabic ones. Phone numbers and calculator values are wrapped in Unicode
  left-to-right isolates (`BidiText.ltr`), so "-5" and "+20 100 123 4567" keep their order in RTL.
- **Disabled rows.** A disabled settings row (for example, the stars when a photo wallpaper is
  chosen) reads as disabled. Its title, subtitle and icon drop to `textTertiary`, and the switch to
  its disabled colours.
- **Light theme.** It keeps the same hues, with dark text on pearl. Contrast is measured in both
  themes.

## 15. The Apple touch (1.1.0)

**Pages: `NoorPage` and `NoorTopBar`.** Every page of a stack (settings, privacy, the Islamic Center,
alarms, spaces, NOOR AI) is a `NoorPage`: the bar's row (back at the start, the page's actions at the
end) with the page's title under it, in `headline` since 2.0 (`largeTitle`, 32/44, until then).
- As the content scrolls up, the large title slides up under the row first, and the row's own small
  title fades in over its last stretch, above a hairline. Scrolling back to the top unfolds it.
- It is never left halfway: once the finger and the fling stop, it settles to the nearer end with
  `standard` (a snap with Reduce motion).
- The content's scroll reaches the bar through nested scrolling, so a `LazyColumn` or
  `verticalScroll` inside a page needs nothing connected. A part that scrolls on its own, such as a
  picker's drum, holds the bar while the finger is on it and while it turns (`holdsTopBar`).
- TalkBack always finds exactly one title, marked as a heading: the large one, or the small one once
  the large one has folded away.
- **Inline** (`largeTitle = false`): only the small title, for a page that opens with a heading of its
  own, such as the Quran reader under its surah frame. Its hairline shows once the content has
  scrolled under the bar.
- The fold survives rotation and the like (`rememberNoorTopBarState`). Where one bar shows several
  pages in turn, give the page as a key, so each page starts large.

**Touch feedback.** NoorTheme provides `NoorHighlightIndication` to every `clickable`, `toggleable`
and `selectable` in place of Material's ripple: a `pressHighlight` wash over what is pressed, on at
once (even for a tap that lifts in the same frame) and fading with `release`. Keyboard focus shows
70 % of it and a hovering pointer 50 %, so the control in focus can always be seen. With Reduce motion
there is no fade, but a tap still shows for 90 ms. Buttons and cards also take `pressScale`: they
shrink to 98 % under the finger (`press`, 100 ms; 97 % with `quick` until 2.0) and spring back
(`bouncySpring`).

**`NoorSwitch`** is drawn, not Material's: a 51 × 31 dp track with a white thumb and a soft shadow.
The thumb stretches 6 dp while pressed, moves with `responsive` and mirrors in RTL (on is to the left
in Arabic). Off, the track is `switchTrackOff` and the thumb gets a `switchThumbRim` ring, so the
control reaches 3:1 on light glass (`ContrastTest`). On a `ToggleRow` the whole row is one toggle for
touch and TalkBack. Alone, a switch still has a 48 dp target.

**`NoorSegmentedControl`**: a glass pill with an `accent` thumb that slides to the choice
(`responsive`), mirrored in RTL. Each option is a tab for TalkBack, with its selected state. Choosing
gives a segment tick. It is used by the Quran index (surahs, juz', bookmarks). The App Library used it
until 2.0, when its views joined the category chips (§16).

**Rows.** `RowIcon` draws a row's icon on a 34 dp chip of its own tint at 16 %, as iOS settings do.
In a `GlassGroup` whose rows lead with icons, `GroupDivider` starts after the icon rather than at the
card's edge.

**Alerts.** `NoorConfirmDialog` (in `core:ui`) asks as an iOS alert does: the question centred in
`titleSmall`, the message in `bodySmall`, then the two answers under a hairline. They sit side by side,
the way out at the start in `accentGlow` and the destructive answer in `danger`. When either label is
too long to share the width, they stack, with the way out last. Each answer is at least 52 dp tall.

**Page transitions.** `NoorMotion.pagePush(forward, rtl)` is the one move between the pages of a
stack. Since 2.0 the new page fades in while drifting 10 dp (`PageShift`) from the end side
(`pageEnter`), and the page it covers fades out drifting the other way (`pageExit`); until then it slid in
by a third of the width. Going back plays it the other way, and RTL mirrors it.
Each page keeps its scroll position when you return to it (`rememberSaveableStateHolder`).

**Haptics.** The app's root replaces `LocalHapticFeedback` with a silent one while
Settings → Gestures → Haptic feedback is off, so every tick in NOOR (gestures, a lifted icon,
switches, segments, the time wheel) follows that one setting. The alarm's ring screen is outside it:
an alarm's vibration has its own setting.

## 16. Luminous Quiet (2.0.0)

Restraint, hierarchy and stillness, from [NOOR_2_DESIGN_EVOLUTION.md](NOOR_2_DESIGN_EVOLUTION.md). Nothing new
blurs, glows for decoration or loops.

**`NoorDock`**: the home's dock as one floating capsule, a single quiet surface with the top-lit edge.
Its one state is `active` (something dragged over it would drop in): the capsule lifts a tone and a
28 × 3 dp mark lights at its top edge, so the state shows in shape as well as colour. The home screen
lays out the slots inside it; persistence, drag and drop and folders are unchanged.

**`NoorChip`**: a compact pill. With `selected` it is one choice of a group: the chosen chip is filled
with `accent`, and TalkBack hears a radio button and its state (put the chips in a `selectableGroup`).
Without it, it is an action such as a suggested question, with an optional icon in `accentGlow`. The
touch area is 48 dp tall around a 34 dp pill, so a row of chips stays light. `ChipsRow`, the App
Library's views and categories, and NOOR AI's suggestions use it.

**Floating glass.** See §7: only floating surfaces keep the hairline edge.

**Titles and type.** Page titles are `headline` (the `largeTitle` token is gone); `numberSmall` sets the
small tabular figures of the prayer timeline.

**Motion.** Press 0.98 over `press` (100 ms); pages fade with a 10 dp drift (`pageEnter` 220 ms,
`pageExit` 180 ms); no looping spec. NOOR AI's orb turns only while listening, thinking or writing; the
edit-mode rings and the widget halo are steady. All of it snaps with Reduce motion.

**The prayer timeline** (home, on the prayer card): five marks on a `track` line. A prayer that has come
is a small solid dot in `textSecondary`, one to come is a ring in `textTertiary`, and the next is larger,
solid `islamic` with a soft halo: gold for the next prayer alone. The filled part of the line is the
exact share of time from the last prayer to the next, computed from the day's times; nothing is filled
before Fajr or on tomorrow's timetable. When the five names and times don't fit side by side (large
text, narrow screen) the timeline becomes a list, one prayer per row, with the same marks.
`ContrastTest` measures the three marks against the prayer card at 3:1.

**Gold.** `islamic` is for what is sacred and for the prayer at hand: the Quran, adhkar, prayer times,
Qibla and the next prayer. Tools (tasbih, calendar, night screen, alarms) take the neutral tone
(`GlyphCircle(sacred = false)`), and Privacy marks its identity and granted permissions in the accent.

**Light theme.** The home, Smart Tools, NOOR AI and the Control Center sit on NOOR's night sky and stay
dark in either theme (`HomeActivity`); the App Library and the pages opened from it follow the chosen
theme. `library_categories_light_ar.png` shows the chips on a light page.
