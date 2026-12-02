# UI foundations: tokens, theme and resource checks, implementation plan

**Goal:** every screen reads one set of colour, type, shape and density tokens. The brand palette is the default; on Android 12+ an opt-in switch builds wallpaper colours at contrast level 0.5. The fork's own wording and theme live in fork-owned files, and CI rejects new emoji, ALL CAPS, banned terms, text-size literals and colour literals. Nothing on screen changes layout yet. Colours change, and the switch and density setting appear in User interface settings.
**Approach:**
- The Material Color Utilities sources (Apache-2.0) are vendored under a fork-owned package. They are used at runtime only on API 31+ for the wallpaper scheme.
- The brand scheme is precomputed into constants, and a JVM test regenerates it from the vendored code and compares, so no API-24 code runs on API 23 to 30.
- `ApplicationTheme` delegates to a fork-owned `ForkTheme`.
- The XML screens get a fork-owned Material 3 theme that maps the same values.
- A Python check with a shrinking baseline runs in a fork-owned workflow.

**Stack:** Kotlin and Java (minSdk 23, compileSdk 37, no core-library desugaring); Compose material3 1.4.0; Material Components 1.14.0; JUnit 4, Robolectric 4.18.1 (`sdk = 37`), Truth; Python 3.11 standard library for the check.
**Spec:** `docs/specs/ui-design/SPEC.md`, rules R04, R05, R06, R07, R08, R09, R10, R11, R36, R38 (resource-check level) and R41. Owner rulings: `docs/specs/ui-design/direction.md`.
**Carry out with:** `dev-engineering-suite:plan-runner`; tick each step as it is done.

## Applies to every task

- **Branch:** `feat/ui-foundations`, cut from `main` at `30cae87d`.
- **Gradle:** run it as `ANDROID_HOME="$HOME/AppData/Local/Android/Sdk" ./gradlew --no-daemon ...` from the repository root. Send long output to `build-logs/`, never to the parent folder. `assembleDebug` needs Go, which this host lacks, so the APK for the device run comes from CI (Task 8).
- **Commits:** follow `CONTRIBUTING.md`: conventional commits in lower case, scope `ui` (or `ci`, `docs` where named), `git commit -s`, ending with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **R41, fork-owned files:**
  - New code goes in `app/src/main/java/com/nutomic/syncthingandroid/theme/` and its subpackages. Tests go in `app/src/test/java/com/nutomic/syncthingandroid/theme/`.
  - New resources go only in files whose names end in `_fork.xml`.
  - Upstream files change only where this plan names them: `ApplicationTheme.kt`, `AndroidManifest.xml` (theme attributes), and `SettingsUserInterfaceScreen.kt` (two rows).
  - `res/values*/strings.xml` and `res/values*/themes.xml` are not edited.
- **Preference keys:** new keys live in the fork-owned `theme/UiPrefs.kt`, not in upstream's `Constants.java`. They are user settings, so `ConfigArchive` exports and restores them unchanged (its denylist does not name them).
- **Tests:**
  - Every new test under `theme/` is Kotlin (`<Name>Test.kt`), because Compose's `Dp` and `Color` are inline value classes that Java cannot call cleanly.
  - Robolectric tests use `@RunWith(RobolectricTestRunner::class)` and `@Config(application = android.app.Application::class, sdk = [37])`, as the existing Java tests do. A pure-JVM test may drop both annotations.
  - Name each test `<what>_<expected>`, and put `// SPEC:ui-design:Rnn` on the line above every test that proves a rule.
- **CPU:** run one Gradle build at a time, never two in parallel, at below-normal priority: `cmd //c "start /belownormal /b /wait gradlew.bat --no-daemon <tasks>"` from Git Bash, with `ANDROID_HOME` set. Before a build, check that no stray `java` test process from another project is spinning (`tasklist | grep -i java`), and leave other projects' processes alone. The owner asked to keep an eye on CPU use.
- **Native build:** the worktree `build-logs/wt-ui-foundations` has no Syncthing submodule, so set `IS_COPILOT=true` for every local Gradle run. This skips `:syncthing:buildNative`, as CI's CodeQL job does. Checked 2026-11-25: `:app:testDebugUnitTest --tests *RobolectricSmokeTest` gave `BUILD SUCCESSFUL` in 2m 28s.
- **Contrast:** every ratio is WCAG 2.x relative-luminance contrast. `theme/Contrast.kt` (Task 3) is the one implementation; tests and the check never compute it another way.

## Already failing before this plan

No tests were failing before this plan. `:app:testDebugUnitTest` on `main` (`30cae87d`), 2026-11-25: `BUILD SUCCESSFUL`, 194 tests, 7 skipped (the symbolic-link tests the host cannot run), 0 failures. The log is `build-logs/foundations-baseline-tests.log`.

## Decisions taken with the owner (2026-11-25)

- **Wallpaper colour engine:** vendor the Material Color Utilities sources. Material Components' copy is `@RestrictTo`, so CI's lint fails on it, and no public API builds a scheme at a chosen contrast level.
- **Resource checks:** a fork-owned workflow, so upstream's `common-build.yaml` stays untouched. The new check is not required until the owner adds it to the `main` ruleset.
- **Existing violations:** a baseline of per-file counts that may only shrink.
- **Icons:** Material Icons Outlined, from the existing `material-icons-extended` dependency. Task 7 amends R11 and R06 to say so.

Planned without asking, because the spec settles it:
- **XML screens in wallpaper mode keep the brand palette.** Material Components can apply wallpaper colours to View themes only at the standard contrast level, where muted text is 4.5:1, and R36 sets 7:1. They follow the wallpaper once they move to Compose (R02).
- **R09's acceptance waits for the first settings row.** It measures a one-line and a two-line settings row in each density. This plan builds the density values (Task 4) but no row component, so that measurement belongs to the backup screen's plan, which builds the first one.
- **R08's acceptance is checked by reading the code.** It says no component overrides its shape outside the theme, and no check enforces that yet. Task 5 sets the default shapes, and nothing in this plan overrides one.

## Cases to watch

- A backup restored onto an Android 9 to 11 phone carries `use_wallpaper_colours = true`: the brand palette is used, and the switch stays hidden (test in Task 4).
- An unknown or missing `ui_density` value is read as Standard (test in Task 4).
- A grey wallpaper (seed chroma near 0) still yields 7:1 for muted text, primary and error at level 0.5 (test in Task 3).
- The fixed warning icon colour stays at 3:1 or more against the wallpaper surface for every test seed, light and dark (test in Task 3).
- System contrast on Android 14+: "high" (1.0) selects level 1.0. Standard and medium select 0.5, and so does Android 12 to 13, which has no setting (test in Task 3).
- No vendored class is loaded on API 23 to 30. The brand scheme is constants, and every vendored class carries `@RequiresApi(31)`, so `lintDebug` reports no `NewApi` (Task 2's proof).
- The check must not flag the middle dot `·`, the ellipsis `…` or dashes, which the spec's wording uses. It must flag `⚠` (U+26A0), `✅`, `→` and the variation selector U+FE0F (tests in Task 1).
- The ALL CAPS rule must not flag short acronyms inside sentences ("QR code", "VPN"). It flags a string with two or more all-caps words of three or more letters, or a whole string in capitals with five or more letters (tests in Task 1).
- "Web GUI" passes and "web GUI" fails: the terms check is case-sensitive where R18's Not column is (tests in Task 1).
- A baseline count may go down but never up. A PR that raises any count, or adds a new file to the baseline, fails (test in Task 1).

## Questions for you

- **Make the new "Fork checks" a required check?** Planned: not required. Adding it to the `main` ruleset is a settings change only you can make; until then it reports but does not block a merge.
- **List the vendored code on the Licenses screen?** The aboutlibraries screen lists Gradle dependencies only, so vendored sources do not appear. Planned: the Apache-2.0 licence file goes beside the sources, plus a line in `theme/mcu/README.md`, and nothing on screen. Saying yes adds one entry to the Licenses screen in Task 2.

---

### Task 1: Fork resource checks in CI

**Files:**
- create `.github/scripts/fork_resource_check.py`, `.github/scripts/test_fork_resource_check.py`, `.github/fork-resource-baseline.txt` and `.github/workflows/fork-checks.yml`

**Depends on:** none
**Provides:**
- `fork_resource_check.py [--write-baseline] [--base <git-ref>] [--branch <name>]`, exiting 0 when clean and 1 with one line per finding. `--branch` defaults to the `GITHUB_HEAD_REF` environment variable, then to `git rev-parse --abbrev-ref HEAD`.
- Rules: `emoji`, `all-caps`, `wording` (R17), `term` (R18), `text-size` (R07), `font-size` (R07), `colour-literal` (R10), `upstream-res` (R41).
- The workflow job `Fork checks / resources`.

What each rule reads:

| Rule | Files | Flags |
|---|---|---|
| `emoji` | `app/src/main/res/values*/strings_fork.xml` | characters of Unicode category `So`, U+1F000 and above, U+FE0F, arrows U+2190–U+21FF |
| `all-caps` | the same | two or more all-caps words of three or more letters, or a whole string in capitals with five or more letters |
| `wording` | the same | "Click", "Tap", "tap", "Go to Settings", "please", "Please", "!" |
| `term` | the same | R18's Not column: `\bWiFi\b`, `Web UI`, `WebUI`, `web GUI` (case-sensitive), `\bconfig\b`, `whitelist`, `sync conditions`, `Syncthing for Android`, `Syncthing Camera`, `Sync. Camera` |
| `text-size` | `app/src/main/res/layout*/**/*.xml` | `android:textSize="<number>(sp\|dp\|px)"` |
| `font-size` | `app/src/main/java/**/*.kt` outside `theme/` | `fontSize\s*=` |
| `colour-literal` | layouts, plus `.kt` outside `theme/` | `#[0-9a-fA-F]{6,8}` in layouts; `Color\(0x` in Kotlin |
| `upstream-res` | `git diff --name-only <base>...HEAD` | any `res/values*/strings.xml` or `res/values*/themes.xml`, unless the branch is named `sync/upstream-*` |

Baseline:
- `.github/fork-resource-baseline.txt` holds one line per file: `<rule>\t<path>\t<count>`.
- The count rules (`text-size`, `font-size`, `colour-literal`) fail when a file's count exceeds its baseline, or when a file with findings is missing from it.
- The string rules have no baseline: no fork string file exists yet.

Steps:
- [x] Write the tests first, in `test_fork_resource_check.py` (stdlib `unittest`, fixtures in a temporary directory):
  - `test_emoji_flags_symbols_and_selector`: flags `⚠`, `✅`, `→` and U+FE0F.
  - `test_emoji_allows_dot_ellipsis_dashes`: passes `"Set · needed to restore"`, `"Saving…"` and `"5–10"`.
  - `test_all_caps_flags_shouted_strings`: flags `"FOLLOW RUN CONDITIONS"` and `"RESTART"`.
  - `test_all_caps_allows_acronyms`: passes `"Show QR code"` and `"VPN over Wi-Fi"`.
  - `test_terms_case_sensitive`: flags `"web GUI"`, passes `"Web GUI"`; flags `"WiFi"`, passes `"Wi-Fi"`; flags `"config"`, passes `"configuration"`.
  - `test_wording_flags_tap_and_menu_paths`: flags `"Tap to fix"` and `"Go to Settings-Troubleshooting"`.
  - `test_count_may_shrink_not_grow`: with a baseline of 3, a count of 2 passes, 4 fails, and a new file fails.
  - `test_upstream_res_change_fails_outside_sync_branch`: a diff touching `res/values/strings.xml` fails on `feat/x` and passes on `sync/upstream-2026-12-01`.
- [x] Run `python -m unittest discover -s .github/scripts -p "test_fork_resource_check.py"`. Expected: fails with `ModuleNotFoundError: No module named 'fork_resource_check'`.
- [x] Write `fork_resource_check.py` with:
  - `check_strings(path) -> list[Finding]`
  - `count_literals(root) -> dict[tuple[str, str], int]`
  - `compare(counts, baseline) -> list[Finding]`
  - `upstream_res_changed(base, branch) -> list[Finding]`
  - `main(argv) -> int`

  `Finding` is a named tuple `(rule, path, line, text)`.
- [x] Run the tests again. Expected: `OK`, 8 tests.
- [x] Run `python .github/scripts/fork_resource_check.py --write-baseline`, then `python .github/scripts/fork_resource_check.py --base origin/main`. Expected: the baseline lists today's counts, and the second run exits 0. For example, `activity_sync_conditions.xml` appears under `text-size`, and `OnboardingScaffold.kt` and `SettingsCustomCertificateScreen.kt` under `font-size` and `colour-literal`.
- [x] Write `.github/workflows/fork-checks.yml`:
  - triggers: `pull_request` and `push` to `main`;
  - one job, `resources`, named "Fork checks / resources", on `ubuntu-latest`;
  - checkout with `fetch-depth: 0`, then `actions/setup-python` 3.11;
  - run the unit tests, then the check with `--base origin/${{ github.base_ref || 'main' }}`.

  Upstream's workflow files are not touched.
- [x] Commit the four files: `ci: check fork resources for emoji, terms and literals`.

### Task 2: Vendor Material Color Utilities

**Files:** create `app/src/main/java/com/nutomic/syncthingandroid/theme/mcu/` with the folders below, `theme/mcu/LICENSE` and `theme/mcu/README.md`
**Depends on:** none
**Provides:**
- `com.nutomic.syncthingandroid.theme.mcu.scheme.SchemeTonalSpot(Hct sourceColorHct, boolean isDark, double contrastLevel)`
- `com.nutomic.syncthingandroid.theme.mcu.hct.Hct.fromInt(int argb)`
- `com.nutomic.syncthingandroid.theme.mcu.dynamiccolor.MaterialDynamicColors`, whose getters (`surface()`, `onSurface()`, `onSurfaceVariant()`, `primary()`, `onPrimary()`, `primaryContainer()`, `onPrimaryContainer()`, `secondary…`, `tertiary…`, `error()`, `onError()`, `errorContainer()`, `onErrorContainer()`, `outline()`, `outlineVariant()`, `surfaceContainer…`, `inverseSurface()`, `inverseOnSurface()`, `inversePrimary()`, `scrim()`) each return a `DynamicColor` with `getArgb(DynamicScheme)`

Steps:
- [x] Copy the Java sources from material-foundation/material-color-utilities at commit `5519f65a77` (2026-11-20). Take the folders `blend`, `contrast`, `dislike`, `dynamiccolor`, `hct`, `palettes`, `scheme`, `temperature` and `utils`; leave out `quantize` and `score`, which build seeds from images. Copy its `LICENSE` beside them.
- [x] Make exactly these changes, and list them in `README.md` with the commit:
  1. `package <folder>;` becomes `package com.nutomic.syncthingandroid.theme.mcu.<folder>;`, with the imports to match.
  2. Every top-level class, interface and enum gains `@androidx.annotation.RequiresApi(31)`, because the sources use `java.util.Optional`, `java.util.function` and streams (API 24) and run only on Android 12+.

  The errorprone annotations stay: `error_prone_annotations` 2.50.0 is already on the compile classpath.
- [x] Run `./gradlew --no-daemon :app:compileDebugJavaWithJavac :app:lintDebug > build-logs/ui-mcu-lint.log 2>&1`. Expected: `BUILD SUCCESSFUL`. `app/build/reports/lint-results-debug.txt` shows 0 errors, no `NewApi` and no `RestrictedApi`, and the 5 warnings already there on `main`.
- [x] Commit: `chore(ui): vendor material color utilities at 5519f65a77`.

### Task 3: Colour schemes and contrast

**Files:**
- create in `theme/`: `Contrast.kt`, `BrandScheme.kt`, `StatusColors.kt` and `WallpaperScheme.kt`
- tests: `ContrastTest.java`, `BrandSchemeTest.java` and `WallpaperSchemeTest.java`

**Depends on:** Task 2
**Provides:**
- `object Contrast { fun ratio(a: Int, b: Int): Double }`, taking ARGB ints.
- `object BrandScheme`:
  - `val light: androidx.compose.material3.ColorScheme` and `val dark: ColorScheme`, as constants;
  - `fun xmlRoles(dark: Boolean): Map<String, Int>`, the values Task 6 writes into the XML colours.
- `data class StatusColors(val running: Color, val paused: Color, val warning: Color, val error: Color, val success: Color)`, with `StatusColors.brand(dark: Boolean)` and `val LocalStatusColors = staticCompositionLocalOf { StatusColors.brand(false) }`.
- `@RequiresApi(31) object WallpaperScheme`:
  - `fun seed(context: Context): Int`, which reads `android.R.color.system_accent1_500`;
  - `fun contrastLevel(context: Context): Double`;
  - `fun colorScheme(seed: Int, dark: Boolean, contrastLevel: Double): ColorScheme`, built with `SchemeTonalSpot` and `MaterialDynamicColors`.

Values: the brand scheme is generated from seed `#0f8ecc` at contrast level 0.5, and these R05 roles are pinned over it:

| `ColorScheme` role | Light | Dark |
|---|---|---|
| `surface`, `background` | `#f6fafd` | `#0f1416` |
| `onSurface`, `onBackground` | `#0b2230` | `#dfe8ee` |
| `primary` | `#005b86` | `#39a8e7` |
| `onPrimary` | `#ffffff` | `#0f1416` |
| `onSurfaceVariant` | `#485861` | `#8ea2ae` |
| `error` | `#b00014` | `#ff746a` |

`StatusColors.brand`: running = primary, paused = muted (`onSurfaceVariant`), warning `#b78a00` / `#ffc107`, error = error, success `#247a3c` / `#2e7d32`.

`contrastLevel`: on API 34+, 1.0 when `UiModeManager.getContrast() >= 1.0f`, otherwise 0.5; on API 31 to 33, 0.5.

Steps:
- [x] Write the tests first:
  - `ContrastTest`:
    - `ratio_blackOnWhite_is21`;
    - `ratio_matchesKnownPair`: `#0b2230` on `#f6fafd` is 15.56 ± 0.01.
  - `BrandSchemeTest`:
    - `// SPEC:ui-design:R05` above `rolesMatchSpec_withinTolerance`: every R05 ratio is within 0.05 of 15.6, 7.0, 7.0, 3.0, 7.0 and 5.1 in light; and 14.9, 7.0, 7.0, 11.4, 7.0 and 3.6 in dark.
    - `constantsMatchGeneratedScheme`: regenerate with `SchemeTonalSpot(Hct.fromInt(0xff0f8ecc), dark, 0.5)`, pin the table's roles, and compare every `ColorScheme` field with `BrandScheme`.
    - `statusColours_apartUnderColourVision`: worst CIEDE2000 is 10.0 or more after deuteranopia and protanopia simulation. Port `colorspace.simulate_cvd` and `delta_e_2000` as a small test helper.
  - `WallpaperSchemeTest`:
    - `// SPEC:ui-design:R04` above `levelHalf_reachesSevenToOne`: for seeds `#0f8ecc`, `#b3261e`, `#808080` and `#2e7d32`, light and dark, `onSurfaceVariant`, `primary` and `error` are 7.0:1 or more against `surface`, and `onSurface` is 11.0 or more.
    - `warningIcon_staysThreeToOne`: `StatusColors.brand(dark).warning` is 3.0:1 or more against each wallpaper surface.
    - `contrastLevel_followsSystemHighOnly`, with Robolectric shadowing `UiModeManager` at sdk 34: 1.0f gives 1.0, and 0.5f and 0f give 0.5.
- [x] Run `./gradlew --no-daemon :app:testDebugUnitTest --tests "*ContrastTest" --tests "*BrandSchemeTest" --tests "*WallpaperSchemeTest"`. Expected: compile failure, `cannot find symbol class BrandScheme`.
- [x] Write the code. Fill `BrandScheme`'s constants once from the generator: a `main` in the test source set, `BrandSchemeGenerator`, prints the Kotlin lines to paste. They are then kept in step by `constantsMatchGeneratedScheme`.
- [x] Run the same command. Expected: `BUILD SUCCESSFUL`, all three test classes pass.
- [x] Commit: `feat(ui): brand and wallpaper colour schemes`.

### Task 4: Preferences and theme choice

**Files:** create `theme/UiPrefs.kt`, `theme/UiDensity.kt` and `theme/ThemeChoice.kt`; tests in `UiPrefsTest.java`, `UiDensityTest.java` and `ThemeChoiceTest.java`
**Depends on:** none
**Provides:**
- `object UiPrefs`:
  - `KEY_USE_WALLPAPER_COLOURS = "use_wallpaper_colours"` (Boolean, default false);
  - `KEY_UI_DENSITY = "ui_density"` (String `"standard"` or `"compact"`, default `"standard"`);
  - `fun density(prefs: SharedPreferences): UiDensity`;
  - `fun useWallpaper(prefs: SharedPreferences, sdkInt: Int): Boolean`, true only when the key is true and `sdkInt >= 31`.
- `enum class UiDensity(val key: String) { STANDARD("standard"), COMPACT("compact") }`:
  - `fun rowPadding(lines: Int): Dp`, the space above the text and again below it;
  - `val headingSpaceAbove: Dp`, `val headingSpaceBelow: Dp`, `val horizontalMargin: Dp`;
  - `val LocalUiDensity = staticCompositionLocalOf { UiDensity.STANDARD }`.
- `enum class ColourSource { BRAND, WALLPAPER }` and `fun ThemeChoice.source(useWallpaper: Boolean, sdkInt: Int): ColourSource`.

Values (R09): the padding total is split equally above and below.

| Lines | Standard total | Compact total |
|---|---|---|
| 1 | 24 dp | 12 dp |
| 2 | 26 dp | 12 dp |
| 3 to 5 | 28 dp | 14 dp |
| 6 or more | 32 dp | 16 dp |

| Measure | Standard | Compact |
|---|---|---|
| headings | 20 dp above, 4 dp below | 12 dp above, 2 dp below |
| horizontal margin | 16 dp | 16 dp |

The heading values add to the row padding to give R09's 32/16 and 18/8 dp.

Steps:
- [x] Write the tests first:
  - `UiDensityTest`: `// SPEC:ui-design:R09` above `rowPadding_matchesTable`, which checks lines 1, 2, 3, 5, 6 and 9 in both densities, and `heading_matchesTable`.
  - `UiPrefsTest`:
    - `density_unknownValue_isStandard`: covers `"huge"`, a missing key and `"compact"`.
    - `wallpaper_belowApi31_isOff`: true at sdk 30 gives false, and at sdk 31 gives true.
  - `ThemeChoiceTest`: `// SPEC:ui-design:R04` above `source_defaultIsBrand`, covering every combination of switch × sdk 30/31.
- [x] Run `./gradlew --no-daemon :app:testDebugUnitTest --tests "*UiDensityTest" --tests "*UiPrefsTest" --tests "*ThemeChoiceTest"`. Expected: compile failure, `cannot find symbol class UiDensity`.
- [x] Write the code.
- [x] Run the same command. Expected: `BUILD SUCCESSFUL`.
- [x] Commit: `feat(ui): density and colour-source preferences`.

### Task 5: Fork theme for Compose

**Files:** create `theme/ForkTheme.kt` and `theme/PrefState.kt`; change `theme/ApplicationTheme.kt`; test in `ForkThemeTest.java`
**Depends on:** Tasks 3 and 4
**Provides:**
- `@Composable fun ForkTheme(content: @Composable () -> Unit)`. It provides `MaterialTheme(colorScheme, typography = Typography(), shapes = Shapes())`, `LocalStatusColors` and `LocalUiDensity`. Dark follows `isSystemInDarkTheme()`, as today.
- `@Composable fun rememberPrefState(key: String, default: T): State<T>`, a `callbackFlow` on the default `SharedPreferences` collected as state.
- `ApplicationTheme(content)` keeps its signature and calls `ForkTheme(content)`.

Steps:
- [x] Write the test first. `ForkThemeTest` has `// SPEC:ui-design:R04` above `schemeFor_brandAndWallpaper`, a Robolectric test of the internal `fun schemeFor(context: Context, source: ColourSource, dark: Boolean): ColorScheme`:
  - `BRAND`, light, returns `BrandScheme.light`;
  - `WALLPAPER` at sdk 31 returns a scheme whose `onSurfaceVariant` is 7:1 or more against its surface.
- [x] Run `./gradlew --no-daemon :app:testDebugUnitTest --tests "*ForkThemeTest"`. Expected: compile failure, `cannot find symbol` (`ForkThemeKt`).
- [x] Write the code. Typography and shapes are Material 3's defaults with the system font (R07, R08); nothing overrides a size.
- [x] Run `./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug > build-logs/ui-theme.log 2>&1`. Expected: `BUILD SUCCESSFUL`, 0 lint errors.
- [x] Commit: `feat(ui): fork theme for compose screens`.

### Task 6: Material 3 theme for the XML screens

**Files:**
- create `res/values/themes_fork.xml`, `res/values-night/themes_fork.xml`, `res/values/colors_fork.xml` and `res/values-night/colors_fork.xml`
- change `AndroidManifest.xml`: `android:theme` on `<application>` and on the three dialog activities
- test in `XmlThemeTest.java`

**Depends on:** Task 3
**Provides:**
- `Theme.SyncthingFork`, with parent `Theme.Material3.DayNight.NoActionBar`. It maps `colorPrimary`, `colorOnPrimary`, `colorSurface`, `colorOnSurface`, `colorOnSurfaceVariant`, `colorError`, `colorOnError`, `colorOutline`, `colorPrimaryContainer`, `colorOnPrimaryContainer` and `android:colorBackground` to `@color/fork_*`, whose values come from `BrandScheme.xmlRoles`.
- It keeps every attribute `Theme.Syncthing.Base` sets today: `windowActionModeOverlay`, `android:listViewStyle`, `android:listDivider`, `drawerArrowStyle`, `actionBarSize`, `spinnerStyle`, `android:spinnerItemStyle`, the `textAppearanceListItem*` trio, and `android:fitsSystemWindows`. `alertDialogTheme` points to `Theme.SyncthingFork.Dialog`.
- `Theme.SyncthingFork.Dialog`, with parent `Theme.Material3.DayNight.Dialog.Alert`.
- `ThemeOverlay.SyncthingFork.Toolbar`, with parent `ThemeOverlay.Material3.Dark.ActionBar`. The layouts that name the old overlay keep it until they are rebuilt (R02), so it is not wired in here.

Steps:
- [x] Write the test first. `XmlThemeTest` has `// SPEC:ui-design:R10` above `forkTheme_resolvesBrandRoles`. With a `ContextThemeWrapper(app, R.style.Theme_SyncthingFork)`, `colorPrimary` resolves to `#005b86` and `colorSurface` to `#f6fafd`. The same test under `@Config(qualifiers = "night")` resolves `#39a8e7` and `#0f1416`.
- [x] Run `./gradlew --no-daemon :app:testDebugUnitTest --tests "*XmlThemeTest"`. Expected: fails with `cannot find symbol: variable Theme_SyncthingFork`.
- [x] Write the four resource files and the manifest change.
- [x] Run `./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug > build-logs/ui-xml-theme.log 2>&1` and `python .github/scripts/fork_resource_check.py --base origin/main`. Expected: `BUILD SUCCESSFUL`, 0 lint errors, check exit 0 (no upstream `themes.xml` changed).
- [x] Commit: `feat(ui): material 3 theme for xml screens`.

### Task 7: Settings rows, fork strings and the spec

**Files:**
- change `settings/SettingsUserInterfaceScreen.kt`
- create `res/values/strings_fork.xml`
- change `docs/specs/ui-design/SPEC.md` and `SPEC-history.md`

**Depends on:** Tasks 1, 4 and 5
**Provides:**
- In User interface settings, after the theme list:
  - a "Density" list with entries "Standard" and "Compact";
  - on API 31+ only, a "Use wallpaper colours" switch, summary "Colours from your wallpaper, at higher contrast".
- Strings `fork_ui_density_title`, `fork_ui_density_standard`, `fork_ui_density_compact`, `fork_ui_wallpaper_colours_title` and `fork_ui_wallpaper_colours_summary`.
- Spec changes:
  - R11 now reads "Icons are Material Icons, outlined, from `material-icons-extended`", with `Not:` Material Symbols, "adds assets the existing set already covers".
  - R06's icon column names `Icons.Outlined.CheckCircle`, `Icons.Outlined.Sync`, `Icons.Outlined.PauseCircle`, `Icons.Outlined.BackHand`, `Icons.Outlined.Info` and `Icons.Outlined.ErrorOutline`.
  - R04's Evidence names the vendored commit instead of "Not checked".
  - R38's resource row names `Fork checks / resources`.

Steps:
- [x] Add the two rows with `rememberPreferenceState(UiPrefs.KEY_UI_DENSITY, "standard")` and `rememberPreferenceState(UiPrefs.KEY_USE_WALLPAPER_COLOURS, false)`, the switch inside `if (Build.VERSION.SDK_INT >= 31)`. `ForkTheme` reads the same keys, so the change shows at once.
- [x] Apply the spec changes through the spec's "Changing a rule" steps: one history row each for R04, R06, R11 and R38, each with `· owner`.
- [x] Run:
  - `python .github/scripts/fork_resource_check.py --base origin/main`;
  - speccheck 1.22.0 `docs/specs/ui-design/SPEC.md --write-index`, then with `--base HEAD`;
  - `./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug`.

  Expected: check exit 0; speccheck 0 BLOCK, with ASKs for R04, R06, R11 and R38 (owner rules, approved 2026-11-25), 0 REPORT; `BUILD SUCCESSFUL`.
- [x] Commit: `feat(ui): density and wallpaper settings, spec follow-ups`.

### Task 8: Device run

**Files:** none (results go in `## Progress`)
**Depends on:** Tasks 1 to 7
**Provides:** the R36 and R10 checks on real screens.

- [x] Stop and ask the owner before pushing: the push and the PR reach outside the working tree. On a yes, push `feat/ui-foundations` and open a PR, so CI builds the debug APK.
- [x] Install the debug build (`.debug` suffix) beside the release app on the owner's phones, never over it: LE2123 (API 34) and A6013 (API 30).
- [x] On each phone, in light and dark:
  - the main screen (tabs, FAB);
  - a folder editor;
  - the folder type dialog;
  - Settings › User interface;
  - Settings › Run conditions.

  Then:
  - On LE2123, turn on "Use wallpaper colours" and repeat the Compose screens.
  - On LE2123, set system contrast to high and check that the colours deepen.
  - Switch Density to Compact and back.
- [x] Log in `## Progress`: what looked wrong, per screen; and whether the A6013 hides the switch.
- [x] Uninstall the debug build after the run, if the owner asks.

## Proof for the whole plan

- `./gradlew --no-daemon :app:testDebugUnitTest :app:lintDebug` ends in `BUILD SUCCESSFUL`, with 194 + the new tests, 7 skipped, 0 failed, and 0 lint errors.
- `python .github/scripts/fork_resource_check.py --base origin/main` exits 0, and the baseline file lists no count above today's.
- CI on the PR: `Build / Build Debug`, `Fork checks / resources` and the CodeQL jobs pass.
- speccheck on `docs/specs/ui-design/SPEC.md` reports 0 BLOCK and 0 REPORT.
- The device run in `## Progress` shows the brand palette on every listed screen, and wallpaper colours on Compose screens only.

## Progress

- Start 2026-11-25: branch `feat/ui-foundations` from `30cae87d`, worktree `build-logs/wt-ui-foundations` (no submodule; `IS_COPILOT=true`). Subagent mode, one task at a time, Gradle at below-normal priority (owner: keep an eye on CPU). Baseline: 194 tests, 7 skipped, 0 failures.
- Owner approved before start: new theme tests in Kotlin; `--branch` flag for the check; Task 8 stops before pushing.
- Task 1: review — no Critical/High; Mediums: three string-rule bypasses, baseline could climb back, sync branches; owner: fix now; owner decided sync/upstream-* branches skip the count rules and rewrite the baseline in the sync PR. Fix round 1 started.
- Task 1: done — commits 30cae87d..f1d706d5 — unittest → Ran 16 tests, OK; fork_resource_check.py --base origin/main → exit 0 (baseline 16 lines). Low, left open: test name test_count_may_shrink_not_grow outdated, error line on stdout, escaped backslash before u decoded.
- Task 2: done — commit b0ee75eb — :app:compileDebugJavaWithJavac :app:lintDebug → BUILD SUCCESSFUL, lint 0 errors / 5 warnings (as main), no NewApi or RestrictedApi; 37 files match upstream 5519f65a77 apart from the two planned edits (runner script); review approved. Rerun of the build skipped to save CPU (owner); the build in Task 3 covers it.
- Task 3: blocked once — the colour-vision test used Machado 2009 matrices (runner brief error) and measured 9.36 for light error/success; the spec floor (10) is calibrated on Viénot, Brettel & Mollon 1999 with 8-bit quantisation (the palette tool). Sent back with that method. Note for owner: under Machado the light error/success pair is 9.4; the lowest warning-on-wallpaper-surface ratio is 3.0004 (passes, thin margin).
- Task 3: done — commit f0342ab8 — ContrastTest, BrandSchemeTest, WallpaperSchemeTest → BUILD SUCCESSFUL, 9 tests, 0 failures (result XMLs read); :app:lintDebug → BUILD SUCCESSFUL. CVD worst: light deutan error/success 10.32, protan 13.12; dark 14.28/14.51. Review approved. Open, not fixed: Medium — light warning #b78a00 is 3.0004 on the worst wallpaper surface (4 seeds only); Low — API 31-33 contrastLevel branch untested; only primaryContainer checked against a direct MCU getter; dark onSurfaceVariant on surfaceVariant about 3.5:1 (avoid that pairing); CVD test lacks a SPEC tag; println in a test.
- Task 4: review — matches the table and keys; two tests lacked SPEC tags (plan rule). Fix round 1 started. Low, left open: Compact padding derived from Standard (integer division) instead of tabulated; `ui_density` read with getString throws if a restored value has another type.
- Task 4: done — commits f0342ab8..57a1410a — UiDensityTest 3, UiPrefsTest 2 (result XMLs), ThemeChoiceTest 1 (implementer run) → 0 failures. Fix round 1 (two SPEC tags) checked by the runner: two comment lines.
- Task 5: review — no Critical/High; Medium: a wrong-typed stored preference crashes every themed screen (also Task 4 Low 3 in UiPrefs); Medium: wallpaper scheme not re-keyed on seed and contrast. Owner: fix both now. Fix round 1 started (includes UiPrefs.kt). Low, left open: dark scheme at sdk 31 not asserted.
- Line endings: BrandScheme.kt, WallpaperScheme.kt, ColourVisionTestHelper.kt, WallpaperSchemeTest.kt (Task 3) were committed with CRLF; the repo uses LF. To normalise in the end-of-branch fix pass. Task 5 fix round 1 normalised its own files.
- Task 5: done — commits 57a1410a..8b9e9936 — full :app:testDebugUnitTest :app:lintDebug (first commit) → 211 tests, 7 skipped, 0 failures; lint 0 errors / 5 warnings; after fix round 1, theme tests → 20 tests, 0 failures, lint unchanged. Scoped re-review: all fixed. Low, left open: bare LocalConfiguration.current read without comment; rememberPrefState takes a convert argument (plan had two); a test prefs file not cleared.
- Task 6: review — colours match BrandScheme, manifest clean; night toolbar white on #39a8e7 is about 2.6:1 (R36 floor failure, treated as High); unmapped M3 roles fall back to baseline purple; test checked only 2 roles; dialog mapping smaller than the main theme. Fix round 1 started (night toolbar overlay in a fork-owned values-night file, full role mapping, per-role test). Device checks for Task 8: night dialog background, status bar under fitsSystemWindows below API 35, fragment_*_dialog layouts that still name Theme.Syncthing.Dialog. Low, left open: materialAlertDialogTheme not set.
- Task 6: done — commits 8b9e9936..93369346 — full suite (first commit) → 216 tests, 7 skipped, 0 failures; after fix round 1 XmlThemeTest → 3 tests, 0 failures (28 roles light and night, night toolbar overlay 7.00:1); lint 0 errors / 5 warnings; fork_resource_check exit 0. Low, left open: the night file shadows upstream ThemeOverlay.Syncthing.Toolbar by name (upstream edits to it will not reach night); night toolbar margin 7.0046; subtitle, icon and menu colours not asserted.
- Task 7: paused once — speccheck --base HEAD gave 4 BLOCKs because the tests citing R04 were written on this branch; the plan named the wrong base. Runner: use --base origin/main (the PR base). R04 keeps its rule text; the XML-in-wallpaper-mode note stays in this plan only (a fourth sentence would break the rule format).
- Task 7: done — commit c18497a0 — :app:testDebugUnitTest :app:lintDebug → BUILD SUCCESSFUL in 12m 18s (other projects' processes were running), 217 tests, 7 skipped, 0 failures (result XMLs); lint 0 errors / 5 warnings; fork_resource_check exit 0; speccheck --base origin/main → 0 BLOCK, 4 ASK (R04, R06, R11, R38, owner-approved), 0 REPORT. Review approved. Runner checked all six R06 icon names exist (CheckCircle and Info in material-icons-core, pulled in by extended).
- Whole-branch review (fresh reviewer, 30cae87d..c18497a0): 0 Critical; High H1 — Material 3 inflates upstream <Button>s as MaterialButton (camera intro buttons black on #005b86, about 2.8:1); Mediums M1 (production code bypasses the tested UiPrefs readers), M2 (status colours stay brand in wallpaper mode; running about 6.99:1), M3 (drawer and Device ID dialog follow the wallpaper inside XML screens), M4 (night toolbar override can clash with a future upstream night style). Owner decisions: XML-hosted Compose pieces stay brand (allowWallpaper flag); status colours follow the active scheme; note the toolbar hazard in CLAUDE.md; fix the Mediums and cheap Lows too. End-of-branch fix pass started.
- Fix pass: commits c18497a0..7d36d75e (e97ab7b9 LF, 2b818420 H1 AppCompat inflater with an inflation test, f540545e M1+L7 converters, f3e2c260 L2 L3 L5 and Task 3 leftovers, c9d1362d M3 allowWallpaper=false for drawer and Device ID dialog, 7d36d75e M4 CLAUDE.md note + L4) — full suite 224 tests, 7 skipped, 0 failures; lint 0 errors / 5 warnings; resource check 0; speccheck 0 BLOCK, 4 approved ASK, 0 REPORT. M2 (status colours follow the scheme) failed colour-vision separation on 3 of 4 wallpaper seeds (red: running = error in dark); held in build-logs/_uif-m2-held/. Owner: fixed brand status colours in every mode (text in a status colour only where 7:1, R06), and fix the switch row the same way as the density row. Final fix round started.
- Fix pass round 2: f1ec1469 — brand status colours in every mode (3:1 on 4 wallpaper seeds, light/dark, levels 0.5 and 1.0), safe wallpaper switch row; full suite 225 tests, 7 skipped, 0 failures; lint 0 errors / 5 warnings; resource check 0; speccheck 0 BLOCK, 4 approved ASK, 0 REPORT. Scoped re-review: all fixed. 6d117e9a: CLAUDE.md names only ThemeOverlay.Syncthing.Toolbar for deletion. Verification (runner): no stubs; R04 R05 R06 R09 R10 tagged app tests; R07 R11 R38 R41 via the resource check and its 16 tests; R08 by reading. Tasks 1-7 done; Task 8 waits for the owner to approve the push.
- R8 check (owner: build locally): :app:assembleRelease (IS_COPILOT=true, no native lib) → BUILD SUCCESSFUL in 4m 56s. Finding: R8 renames androidx.appcompat.app.AppCompatViewInflater (to `ri`), so the theme's viewInflaterClass name no longer resolves in release; AppCompat catches that, logs at INFO with a stack trace once per activity, and falls back to the same class, so buttons still inflate as AppCompat. Proposed fix: viewInflaterClass = @null in themes_fork.xml (lines 57, 126), which makes AppCompat construct its default inflater directly with no lookup by name; awaiting owner. Wallpaper code is reached only from ForkTheme.kt behind SDK_INT >= S (lines 33-35, 56-57). Resource shrinker kept every fork resource in use; ThemeOverlay.SyncthingFork.Toolbar is removed as unused (only a test names it). Phone run: a local build has no Syncthing binary (Go not installed) and debug APKs are signed only in CI, so Task 8 still needs the CI APK.
- R8 fix (owner: fix it): commit 484d4df3 — viewInflaterClass = @null in both fork themes; XmlInflationTest.forkThemes_clearViewInflaterClass failed first (expected null, was androidx.appcompat.app.AppCompatViewInflater), then passed. :app:testDebugUnitTest :app:lintDebug :app:assembleRelease → BUILD SUCCESSFUL in 7m 6s, 225 tests, 7 skipped, 0 failures; lint 0 errors / 5 warnings; resource check 0; aapt2 dump of the release APK shows viewInflaterClass=@null in Theme.SyncthingFork and Theme.SyncthingFork.Dialog. Task 8 still needs the CI APK (push not yet approved).
- Pre-merge gap check (owner): PR #12 checks all green, no code-scanning alerts, no leftovers in the diff. Gap: the licences screen (AboutLibraries, built from Gradle metadata) did not list the copied Material Color Utilities. Owner: add it. Commit 54a3ff46 — app/aboutlibraries/libraries/material-color-utilities.json plus aboutLibraries { collect { configPath } } in app/build.gradle.kts; VendoredLicenceTest failed first (entry null), then passed. :app:testDebugUnitTest :app:lintDebug → BUILD SUCCESSFUL in 7m 56s, 226 tests, 7 skipped, 0 failures; lint 0 errors / 5 warnings; resource check 0. Pushed.
- Task 8 device run (CI APK of 484d4df3, installed beside the release app on LE2123 API 34 and A6013 API 30; owner granted the debug app's onboarding permissions). Checked in dark and light: onboarding, main (Folders/Devices/Status), drawer, Device ID dialog, Settings and User interface, Density Standard -> Compact -> Standard (stored "standard"), add-folder screen, AppCompat discard dialog, camera intro; LE2123 with wallpaper colours on (red wallpaper) and system contrast 1.0. Fine: brand palette, night toolbar text, status bar below API 35, drawer and Device ID stay brand in wallpaper mode, wallpaper scheme follows the seed and gains contrast at 1.0, AppCompat buttons on the camera intro (H1). Found and fixed (commit 9fc94a6c, XmlInflationTest +4 tests, each failed first): the main tab strip (selected tab colorPrimary on colorPrimary, 2.1/2.2:1; unselected faint) and AppCompat alert dialogs (buttons magenta #FF00FF, text in Material 3 stock colours). Full suite 230 tests, 7 skipped, 0 failures; lint 0 errors / 5 warnings; resource check 0. Open for the owner: primary on surfaceContainerHigh (dialog background) is 5.43:1 light, 4.81:1 dark, below R36's 7:1 for small text (Compose dialog buttons). Upstream, not this branch: camera intro buttons black on #5a595b in dark (about 3:1); Italian "Condividi" wraps mid-word in the Device ID dialog; fork strings are English-only. Not checked: FolderType/PullOrder/Versioning dialog activities (need a real folder granted); Low: off switch thumb near-black in light mode. System dark mode and contrast restored on both phones.
- Owner: dialog text buttons must reach 7:1 -> darker primary, applied everywhere. Commit a7c92e5b — primary #004872 light / #68ccff dark (CIELAB a* b* kept, L* shifted): 7.11 / 7.07 on surfaceContainerHigh, 9.22 / 10.31 on surface, labels 9.68 / 10.31. BrandSchemeTest (new primaryOnDialogBackground_atLeast7, R05 ratios) failed first (7.04 vs 9.22; 5.43 on container high), then passed. SPEC R05 row, evidence, acceptance and Since, SPEC-history line, direction.md note; --write-index rebuilt the acceptance list. Full suite 231 tests, 7 skipped, 0 failures (colour-vision tests included); lint 0 errors / 5 warnings; resource check 0; speccheck 0 BLOCK, 5 ASK (R04 R05 R06 R11 R38, owner-approved), 0 REPORT. Not covered: primary on surfaceContainerHigh in wallpaper mode (MCU at level 0.5 targets surface). Pushed; device re-check waits for CI's APK.
- Task 8 re-check (owner): CI APK of a7c92e5b installed over the debug build on both phones. Dark and light: main tabs readable on both phones (labels in the toolbar text colour, indicator under the selected tab); discard dialog buttons fork primary in sentence case, measured on screen 10.31:1 dark (#68ccff on #0f1416) and 9.22:1 light (#004872 on #f6fafd); Compose density dialog Cancel 7.07:1 dark (#68ccff on #2f3337) and 7.11:1 light (#004872 on #dadde2). System dark mode and contrast restored on both phones. Task 8 done.
- Colour pass (owner, color-optimization-core): dk audit over app/src/main (30 declared pairs) — fork tokens hold; flagged night onSurfaceVariant on surfaceVariant 3.55:1 is the onboarding's disabled Continue (WCAG-exempt), and error/errorContainer dE is a fill and its container, not categories. Low, left open: onboarding's unselected page dots 1.97:1 dark / 1.23:1 light. Fork status set worst dE 10.3 (deutan, light). Upstream colours on screen failed R36: list status text 1.82-6.86:1, green/orange 3.3 under deuteranopia; FAB icon 2.63:1; share links 1.55:1; camera intro text 4.44:1, dark buttons 3.01:1; usage dialog at night 1.29:1. Owner: remap as proposed. Commit b0fad92e — values-v23 / values-night-v23 overrides (fork-owned), night Theme.Syncthing.GreyButton override, lint.xml ignores ObsoleteSdkInt for those folders, CLAUDE.md sync note. UpstreamColourOverrideTest (3 tests) failed first, then passed. Full suite 234 tests, 7 skipped, 0 failures; lint 0 errors / 5 warnings; resource check 0. Pushed.
- Colour remap on the phones (CI APK of b0fad92e, both phones, dark and light), measured from screenshots: exit button #68ccff with black icon 11.67:1 (dark), #004872 with white icon 9.68:1 and 9.22:1 against the page (light); camera intro white text on #3e5663 7.73:1, buttons black on #d6d7d7 14.56:1 in both modes. Not seen on a device: list status colours (the debug app has no folders or devices), the share screen (closes when there are no folders), the usage-reporting dialog (shown only when Syncthing asks); all three are covered by UpstreamColourOverrideTest. System dark mode and contrast restored on both phones.
- Superseded on 2026-12-02 by fix/theme-container-contrast: R05's muted, error, warning and success values and the surface steps moved so every text role reaches 7:1 on every container (R36), and R05's ratios in BrandSchemeTest moved with them; the ratios listed in Task 3 above are the 2026-11-25 values.
