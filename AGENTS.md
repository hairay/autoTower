# AGENTS.md

## Build & Run

```bash
./gradlew assembleDebug          # compile debug APK
./gradlew build                  # full build (release)
./gradlew tasks --group=verification  # list lint/test tasks
```

- Requires JDK 17, Android SDK 34, Kotlin 2.0.21, AGP 8.5.2.
- SDK path is in `local.properties` (gitignored).

## Architecture

- Single-module Android app (`:app`), package `com.hairay.autotower`.
- **Entry points**: `MainActivity` (launcher) + `AutoTowerAccessibilityService` (background accessibility service).
- **Board model**: 6 columns × 5 rows, stored as flat `IntArray` (index = `row * 6 + col`). This is `BoardDef.COLS=6, ROWS=5, SIZE=30`. Do not assume 6 rows.
- Board is 0-indexed flat array; `pos / 6 = row`, `pos % 6 = col`.
- 6 rune types: Water=0, Fire=1, Wood=2, Light=3, Dark=4, Heart=5.

## Key Packages

| Package | Purpose |
|---|---|
| `model/` | Board, BoardDef, Rune (data only, no Android deps) |
| `logic/` | Solver (beam-search), Evaluator (combo/cascade resolution) |
| `ui/` | BoardView custom View (simulator) |
| `accessibility/` | AccessibilityService, calibration, gesture playback, template matching, Prefs |

## Conventions

- SharedPreferences keyed through `Prefs` object (singleton), file name `"autotower"`. Never use a different prefs file or key prefix.
- Build feature `viewBinding = true` is enabled.
- `minSdk = 30`, but `AccessibilityService.takeScreenshot()` requires API 34+ at runtime. The app guards this with a version check in the service.
- Default target game package is `com.madhead.tos.zh` (stored in `Prefs.defaultTosPackage`).
- No tests, no lint/typecheck config, no CI.

## Edge Cases & Gotchas

- `Solver.solve()` takes a flat `IntArray` of length 30. Path output is a list of flat indices.
- `Evaluator.score()` copies its input; `Evaluator.resolve()` mutates in place.
- Board rows are written top-to-bottom (row 0 is top); gravity compacts downward (higher row index = lower on screen).
- `Board.swap(a, b)` mutates the existing instance — it does not return a new Board. Use `Board.copy()` first if you need the original preserved.
- Template matching images are stored/loaded via `TemplateStore`, not SharedPreferences.
- `RuneClassifier` can use either HSV color-distance matching or template matching depending on available data.
