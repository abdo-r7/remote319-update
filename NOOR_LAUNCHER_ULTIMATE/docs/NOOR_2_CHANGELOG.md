# NOOR 2.0 Design Upgrade — Package Notes

## What was added
- `docs/NOOR_2_DESIGN_EVOLUTION.md`: screen-by-screen visual direction, design language, motion, accessibility, device constraints, implementation plan and definition of done.
- `docs/CLAUDE_CODE_NOOR_2_UPGRADE.md`: detailed execution brief for implementing the redesign in the existing source tree.

## Important status
This package contains the original NOOR 1.0.0 source unchanged, plus the design specification and implementation brief. The Kotlin UI has not yet been redesigned in this package, and no new APK is claimed. The existing README/test report documents 881 automated passing tests and 131 screenshot baselines; the physical Infinix HOT 60 Pro validation remains pending.

## Guardrails
Preserve app identity, signing, database schema, backup format, religious source text, permissions, privacy model, existing features and saved user layouts. A visual redesign must pass the existing tests and be validated on the actual device before release.
