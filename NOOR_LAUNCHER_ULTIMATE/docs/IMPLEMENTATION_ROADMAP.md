# NOOR Launcher — Implementation Roadmap

## Phase 1 — Launcher Core
- Query installed launchable apps through PackageManager.
- Build app drawer, favorites, folders, paging and search.
- Implement drag/drop and home editing.
- Register and validate HOME role/default launcher behavior.

## Phase 2 — Interaction
- Gesture detector with configurable actions.
- Avoid conflicts with Android system navigation.
- Add settings screen and persisted preferences using DataStore.

## Phase 3 — Islamic Center
- Prayer calculation library with selectable methods and manual offsets.
- Qibla using location + rotation sensors with calibration guidance.
- Quran text from a verified source with provenance and offline storage.
- Adhkar content with references.

## Phase 4 — Widgets and AI
- AppWidgetHost for third-party widgets.
- Native NOOR widgets.
- Provider abstraction for optional AI backend.
- No embedded API secrets; explicit consent for network features.

## Phase 5 — Privacy and Performance
- BiometricPrompt for protected NOOR features.
- Explain limitations of launcher-level app hiding/locking.
- Baseline profiles, startup tracing, memory and battery tests.

## Release gates
- No fake prayer times or fabricated religious content.
- No misleading system controls.
- No unnecessary background services.
- Test on physical Infinix Hot 60 Pro.
