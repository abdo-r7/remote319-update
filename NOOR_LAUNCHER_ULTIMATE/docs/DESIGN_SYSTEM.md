# NOOR Design System

> **بالعربية:** هوية نور: بساطة وأناقة بنكهة أبل، وذكاء أندرويد، وهوية إسلامية، وواجهة زرقاء
> مستقبلية هادئة. كل القيم البصرية (الألوان، الخطوط، المسافات، الزوايا، الحركة) معرّفة مرة واحدة
> في وحدة `core:designsystem`. لتغيير أي قيمة في التطبيق كله عدّل ملفًا واحدًا (الجدول في القسم 9).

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

## 2. Colour

Raw palette: `NoorPalette` in `core/designsystem/.../theme/NoorColors.kt`. Components never read the
palette; they read **semantic** tokens from `Noor.colors`.

| Token | Dark (default) | Light | Use |
|---|---|---|---|
| `background` | Midnight Navy `#071426` | Pearl White `#F4F8FF` | Window background |
| `backgroundTop` / `backgroundBottom` | `#0B1E3A` / `#040B16` | `#F4F8FF` / `#E4ECF8` | Vertical background gradient |
| `sheet` | `#0B1B33` | `#F4F8FF` | Bottom sheets |
| `glassBody` | Navy Raised `#0D2140` @ 58 % | White @ 40 % | Frosted base under glass |
| `glass` / `glassStrong` | Pearl @ 8 % / 13 % | White @ 72 % / 88 % | Glass fill |
| `glassBorderTop` / `glassBorderBottom` | Pearl @ 22 % / 5 % | White / Navy @ 8 % | Light-catching hairline |
| `textPrimary` | Pearl White | Midnight Navy | Main text |
| `textSecondary` | Secondary `#A7B8CF` | Slate `#4E5F78` | Supporting text |
| `textTertiary` | Secondary @ 72 % | Slate @ 80 % | Captions, hints |
| `accent` / `onAccent` | Electric Blue / Pearl | Electric Blue / Pearl | Primary actions, selection |
| `accentGlow` | Neon Cyan | Electric Blue | Focus rings, edit-mode halo, active states |
| `islamic` / `islamicDeep` | Sacred Gold / Gold Deep | Gold Deep / Gold Deep | Islamic glyphs only |
| `danger` | `#FF5A6E` | `#D7263D` | Destructive actions only (uninstall, clear) |
| `scrim` | Navy Deep @ 72 % | Navy @ 45 % | Behind sheets |
| `divider` | Pearl @ 8 % | Navy @ 8 % | Hairlines |

Rules:
- Glow (`accentGlow`) only marks focus, selection, the next prayer or edit mode. It is never
  decoration.
- Text on glass uses `textPrimary` or `textSecondary`. `glassBody` keeps it readable over the sky
  and stars.
- `danger` is never used for anything that isn't destructive.

## 3. Typography

One family for Arabic and Latin: **IBM Plex Sans Arabic** (SIL OFL 1.1), in Light, Regular, Medium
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

All sizes are in `sp`, so they follow the system font size. Layouts are tested at the default size;
large-font checks are on the device QA list ([TESTING.md](TESTING.md)).

Numerals: Western (0123) by default, or Eastern Arabic (٠١٢٣) in Settings → Appearance. Every
number in NOOR goes through `NoorFormat`/`Numerals`, so the choice applies everywhere.

## 4. Spacing, radii and sizes (`NoorDimens.kt`)

| Spacing | xxs | xs | sm | md | lg | xl | xxl | xxxl | screen margin |
|---|---|---|---|---|---|---|---|---|---|
| dp | 2 | 4 | 8 | 12 | 16 | 20 | 24 | 32 | 20 |

| Radius | sm | md | lg | xl | pill |
|---|---|---|---|---|---|
| dp | 12 | 18 | 24 | 32 | 50 % |

| Size | dp |
|---|---|
| App icon | 56 (scaled 70–130 % by the user) |
| Dock icon | 54 |
| Dock height | 84 |
| Touch target (minimum) | 48 |
| Search bar height | 52 |
| Glyph | 24 (small 18) |

## 5. Shape

`ContinuousRoundedShape`: corners whose curvature eases into the straight edges ("corner
smoothing" 0.6) instead of the abrupt join of a circular arc. `NoorShapes.small/medium/large/
extraLarge` use radii sm–xl. Material components get matching corner-based shapes.

App icon masks (user choice): squircle (default), circle, rounded square, teardrop, or the system's
own shape.

## 6. Glass

`Modifier.glass()` / `GlassSurface` is built from three cheap layers, with **no real-time blur**:

1. a frosted navy body (`glassBody`),
2. a top-lit vertical sheen (`glass` / `glassStrong`),
3. an optional faint accent tint,

plus a 1 dp gradient hairline border (`glassBorderTop → glassBorderBottom`).

A `RenderEffect` backdrop blur would re-render every frame and cost battery on a 144 Hz panel.
Depth comes from layering instead. This follows the brief's rule against heavy effects.

## 7. Motion (`NoorMotion.kt`)

| Spec | Value | Use |
|---|---|---|
| `quick` | 140 ms, ease-out-quint | Small state changes, fades out |
| `standard` | 240 ms, ease-out-quint | Most transitions |
| `emphasized` | 360 ms, ease-in-out-cubic | App Library opening |
| `gentleSpring` | no bounce, medium-low stiffness | Positions |
| `bouncySpring` | damping 0.82, medium stiffness | Icons settling after a drop |

**Reduced motion.** When the user turns on Reduce motion, Battery Saver is on, or system animations
are off, every spec becomes an instant snap. Decorative motion (twinkling stars, the edit-mode halo
pulse) stops. Edit-mode icons slide to their new places with springs, or jump when motion is
reduced.

Edit mode in NOOR is a soft cyan **halo** around each icon, with a minus badge. It does not use
the jiggling icons of other platforms.

## 8. Iconography and imagery

- **NoorIcons**: 47 glyphs drawn in code on a 24 dp grid with 1.75 dp rounded strokes (search, mic,
  Quran, Qibla, tasbih, mosque, crescent, eight-pointed star, …). There is no icon font and no
  extended Material icon library. Glyphs are tinted by the caller.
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
  - The user can switch to the system wallpaper instead (Settings → Appearance → Wallpaper).

## 9. Where to change things

| To change | Edit |
|---|---|
| A brand colour | `NoorPalette` in `core/designsystem/.../theme/NoorColors.kt` |
| What a colour is used for | `noorDarkColors()` / `noorLightColors()` in the same file |
| Text sizes and weights | `NoorTypography` in `NoorType.kt` |
| Spacing, radii, icon and dock sizes | `NoorDimens.kt` |
| Corner smoothing | `ContinuousRoundedShape(smoothing = …)` in `NoorShapes.kt` |
| Animation durations and easing | `NoorMotion.kt` |
| Glass recipe | `component/Glass.kt` |
| Sky colours per time of day | `wallpaper/NoorDynamicWallpaper.kt` |

After a visual change, re-record and review the screenshots:
`./gradlew :app:recordRoborazziDebug` → `app/src/test/screenshots/`.

## 10. RTL and accessibility

- Arabic is the default resource language (`values/`); English is `values-en/`. Layouts use
  start/end, never left/right. In RTL the first grid cell, the first dock slot and the page order
  start on the right, including drag-and-drop targets.
- Every interactive element has a TalkBack label (`contentDescription`, `onClickLabel`, role).
  Edit mode adds custom actions: move earlier, move later, remove.
- Minimum touch target is 48 dp. One exception: the edit-mode remove badge is a 28 dp target,
  because a 48 dp one would cover the icon it belongs to. The same action is also a TalkBack
  action and an item in the icon's long-press menu.
- The light theme keeps the same hues with dark text on pearl.
