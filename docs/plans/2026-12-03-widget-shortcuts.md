# Home-screen widget and launcher shortcuts: implementation plan

**Goal:** the last two glance surfaces read step 4's one run-state model:
- a home-screen widget (ui-design R26) with the state's icon, glance word, one line of text and the state button;
- launcher shortcuts (R27): two run-state shortcuts that follow the current force choice, plus "Show device ID" and "Add device".

**Approach:**
- **Tested logic:** every word, icon, colour and choice is decided in small fork-owned Kotlin functions with unit tests (`WidgetModels`, `WidgetColours`, `WidgetLayouts`, `RunShortcuts`). The widget's RemoteViews code and the shortcut publishing only apply what they return.
- **Widget:** classic `AppWidgetProvider` with RemoteViews. No Glance dependency is added.
- **Colours** follow the app's colour choice (R04):
  - below Android 12, brand colours from night-qualified colour resources;
  - from Android 12, light and dark colour pairs set with `RemoteViews.setColorInt` and `setColorStateList`, so the system swaps them when dark mode changes.
- **Updates:** one process-wide listener on `LiveRunState`, installed in `SyncthingApp`, redraws the widget when what it shows changes. A preference listener republishes the shortcuts when the force choice changes.
- **Upstream files** get small hooks only: the manifest, `SyncthingApp`, `MainActivity` and `DeviceActivity`.

**Stack:** Kotlin and Java (minSdk 23, compileSdk 37); `androidx.core` (`ShortcutManagerCompat`); JUnit 4, Robolectric 4.18.1 (`sdk = 37`), Truth.

**Spec:**
- `docs/specs/ui-design/SPEC.md`: rules R26 and R27, with R04, R06, R20, R21, R24, R25 and R37 for what they reuse, and R17, R18, R36 and R41 for wording and floors.

**Carry out with:** `dev-engineering-suite:plan-runner`; tick each step as it is done.

## Applies to every task

- **Branch and worktree:** `feat/widget-shortcuts`, cut from `origin/main` at `23cbd25b`, in the worktree `build-logs/wt-widget`. The plan file stays in the main checkout, uncommitted.
- **Gradle:** from the worktree root in Git Bash, with `export IS_COPILOT=true ANDROID_HOME="$(cygpath -w "$LOCALAPPDATA/Android/Sdk")"`:
  - run it as `cmd //c "start /belownormal /b /wait gradlew.bat --no-daemon <tasks>" > ../<name>.log 2>&1`;
  - pass `--tests` patterns unquoted inside `cmd //c "…"`, because quoted patterns match nothing;
  - one build of this project at a time;
  - read results from `app/build/test-results/testDebugUnitTest/*.xml`, not the console.
- **Commits:**
  - conventional, lower case, with the scope `widget`, `shortcuts` or `docs`;
  - `git commit -s`, ending with the `Co-Authored-By` line the session gives;
  - add files by path;
  - LF line endings only: check that `git ls-files --eol <files>` shows `i/lf` before each commit.
- **R41, fork-owned files:**
  - New code goes in `com.nutomic.syncthingandroid.status`.
  - New strings go only in `res/values/strings_fork.xml` and `res/values-it/strings_fork.xml`, with the text in the String table below. Every English key gets its Italian line in the same commit.
  - New colours go in `res/values/colors_fork.xml` and a new `res/values-night/colors_fork.xml`.
  - New drawables are named `fork_ic_*` or `fork_widget_*`, and layouts `fork_widget_*`.
  - Upstream files change only where a task names them, as hooks of a few lines each. Upstream `res/values*/strings.xml` and the themes are not edited.
- **Wording:**
  - R17 and R18 apply: sentence case; no "please", "tap", "click", "!", ALL CAPS, emoji or arrows; "Wi-Fi".
  - Apostrophes are escaped as `\'`, and a literal `%` in a format string is `%%`.
  - The resource check enforces this.
- **Tests:**
  - Kotlin, Robolectric, with `@RunWith(RobolectricTestRunner::class)` and `@Config(application = android.app.Application::class, sdk = [37])`.
  - Name tests `<what>_<expected>`, with `// SPEC:ui-design:Rnn` above each test that proves a rule.
  - Reuse the helpers in `app/src/test/java/com/nutomic/syncthingandroid/status/` and `runstate/`.
- **What exists to build on** (step 4, merged):
  - **`runstate/`:**
    - `RunSnapshot(serviceRunning, state, decision, syncCompletion, onlineDevices)`;
    - `LiveRunState.current()`, `snapshot`, `addListener` and `removeListener` (main thread);
    - `RunState` with `word` and `glanceWord`;
    - `StateAction` (PAUSE, RUN_ANYWAY, FOLLOW_RULES, OPEN_STATUS) with `label` and `forceStateAfter`;
    - `StateButtons.buttonFor(state)` and `StateButtons.perform(action, context)`;
    - `RunReasons.shown`, `shortText` and `forcedReason`.
  - **`status/`:**
    - `StateActionReceiver.pendingIntent(context, action)`, with one request code per action; OPEN_STATUS gives an activity PendingIntent to `MainActivity` with `EXTRA_OPEN_STATUS`;
    - `TileModels.of`, the pattern the widget model follows;
    - `NotificationContents.of`, for the texts reused below;
    - the drawables `fork_ic_state_running`, `_syncing`, `_paused`, `_forced`, `_starting` and `_fault`.
  - **`theme/`:**
    - `schemeFor(context, source, dark)` (internal) and `sourceFor(useWallpaper, allowWallpaper, sdkInt)`;
    - `UiPrefs.useWallpaper(prefs, sdkInt)`;
    - `BrandScheme.light` and `.dark`, and `StatusColors.brand(dark)`;
    - `Contrast.ratio(a, b)`.
  - `MainActivity.showQrCodeDialog()` shows the device ID dialog from the stored device ID; it needs no service.
  - `DeviceActivity.createIntent(context)` opens a new-device form; its QR button starts `QRScannerActivity` for a result.

## Already failing before this plan

None known. On `main` at `edad1352`, which has the same code as `23cbd25b`, PR #20 gave 459 tests, 0 failures and 10 skipped (the symbolic-link and POSIX-rename tests this host cannot run), and lint 0 errors. The runner runs `:app:testDebugUnitTest :app:lintDebug` once before Task 1 to confirm.

## Choices made where the spec is silent (review with the plan)

- **"Follow rules", not "Follow my rules":** the shortcut uses R25's existing label, so the action has one name everywhere (the notification, the tile, Status, the widget). Task 1 changes R27's row to match.
- **Which run-state shortcuts show** depends on the stored force choice, not on the live state. The forced states are exactly the force choices, so the result is R27's table. It also works while the app is exited, when there is no live state:

  | Force choice | Shortcuts |
  |---|---|
  | follow rules | "Run anyway", "Pause" |
  | Run anyway | "Pause", "Follow rules" |
  | Pause | "Run anyway", "Follow rules" |

- **Run-state shortcuts with the app exited:**
  - "Run anyway" and "Follow rules" store the choice and start the service, so Syncthing runs if allowed.
  - "Pause" stores the choice and starts nothing.
  - None of them opens a screen.
- **"Add device"** opens the new-device form and starts its QR scanner at once. R27 says "opens the QR scanner"; going through the form gives the scanned ID somewhere to land.
- **Before onboarding is finished,** every shortcut opens the onboarding instead.
- **Widget with the app exited:** it reads "Syncthing" with "Not running", the paused icon and no button, and a tap opens the app (the tile's rule, R25).
- **Widget text per state:**
  - The word is the R20 glance word ("Paused", not "Paused by your rules"), as R26's acceptance expects ("Paused" with "No Wi-Fi").
  - The line:

    | State | Line |
    |---|---|
    | Running, completion 0 or more | "Up to date · N devices" (the notification's plural) |
    | Running, completion −1 | "No devices connected" |
    | Syncing | "42% · N devices" (new plural) |
    | Paused by your rules, Paused by you, Running anyway | the first short reason |
    | Starting | none |
    | Stopped | "Open Status to see why." |

- **Widget colours:**
  - Background: `surfaceContainer`.
  - Word and line: `onSurface` and `onSurfaceVariant`. R36 keeps both at 7:1 on every container step.
  - Icon: the R06 role colour. Primary is used for running, syncing and the forced states; `onSurfaceVariant` for paused and starting; `error` for stopped.
  - Button: a text button in `primary`.
- **Widget size switch:** below 250 dp of width the 2 × 1 layout is used, otherwise 4 × 1.
  - On Android 12 and later the system picks between the two layouts by size.
  - Below Android 12, `onAppWidgetOptionsChanged` reads `OPTION_APPWIDGET_MIN_WIDTH`.
- **Corner radius:** `@android:dimen/system_app_widget_background_radius` from Android 12, and 16 dp below.
- **TV (R37):** no shortcuts are published where `FEATURE_LEANBACK` is present. The widget needs no change, because TV launchers do not host widgets.

## Cases to watch

- **App exited:** the widget reads "Syncthing" / "Not running", and the shortcuts still follow the stored force choice (Tasks 2, 5).
- **Syncing with no devices left** (completion −1): "No devices connected", not "-1%" (Task 2).
- **One device:** "Up to date · 1 device" and "42% · 1 device" (Task 2).
- **Dark mode switched while the widget is on screen:** the colours follow without a redraw. Below Android 12 this comes from night-qualified resources; from Android 12, from the light and dark pairs (Tasks 3, 4).
- **Wallpaper colours turned on or off:** the next redraw uses the new source. The listener also redraws on the preference change (Tasks 3, 4).
- **Widget added while the service never ran in this process:** `onUpdate` draws `LiveRunState.current()`, which is the not-running state (Task 4).
- **Many state changes in a burst** (sync progress): the widget redraws only when its model changes, so 42% → 43% redraws but a new decision with the same words does not (Task 4).
- **Narrow widget:** the line is cut with an ellipsis, and the button shows its icon only, with the label as its content description (Task 4).
- **Privacy:** the model takes no device, folder or network name as input, so none can appear (Task 2).
- **Shortcut tapped before onboarding:** onboarding opens (Task 5).
- **Italian:** the new plural and labels pass the key-parity and placeholder checks (Tasks 2, 5).

## Questions for you

None open. Review the choices above and the String table: approving the plan approves them.

## String table

| Key | English | Italian | Task |
|---|---|---|---|
| `fork_widget_progress` (plural: one / other) | `%1$d%% · %2$d device` / `%1$d%% · %2$d devices` | `%1$d%% · %2$d dispositivo` / `%1$d%% · %2$d dispositivi` | 2 |
| `fork_widget_label` | `Run state` | `Stato di esecuzione` | 4 |
| `fork_widget_description` | `Shows whether Syncthing runs, and why` | `Mostra se Syncthing è in esecuzione, e perché` | 4 |
| `fork_shortcut_show_device_id` | `Show device ID` | `Mostra ID dispositivo` | 5 |
| `fork_shortcut_add_device` | `Add device` | `Aggiungi dispositivo` | 5 |

The quantity form is chosen by the device count (`%2$d`). The run-state shortcuts reuse `fork_action_run_anyway`, `fork_action_pause` and `fork_action_follow_rules`. The widget reuses `fork_tile_app_label`, `fork_tile_not_running`, `fork_notification_up_to_date`, `fork_notification_no_devices` and `fork_notification_stopped_text`.

---

### Task 1: Spec changes

**Files:** change `docs/specs/ui-design/SPEC.md` and `docs/specs/ui-design/SPEC-history.md`
**Depends on:** none
**Provides:** the rule text later tasks build to

- [x] Edit the spec rules with the words and choices above:
  - **R26:**
    - Add a Values table with the line per state, including the not-running row.
    - Say that the word is the glance word.
    - Add the colour roles, the 250 dp size switch and the corner radius.
  - **R27:**
    - Change "Follow my rules" to "Follow rules".
    - Add that the run-state shortcuts follow the stored force choice, with the force-choice table.
    - Add the exited-app behaviour.
    - Say that "Add device" opens the new-device form with its scanner started.
    - Add that shortcuts open onboarding until it is finished, and that none are published on TV.
- [x] Add one history row per changed rule, `- 2026-12-03 · Rnn · changed · <what> · owner`, and change each changed rule's `Since:` line to `2026-12-03 · owner · <what>`.
- [x] Run speccheck: `SC=$(ls -d ~/.claude/plugins/cache/*/dev-engineering-suite/*/skills/project-spec-writer/scripts/speccheck.py | sort -V | tail -1); python "$SC" docs/specs/ui-design/SPEC.md --base origin/main`. Expected:
  - ASK only for R26 and R27;
  - BLOCK only for files that cite R26 or R27 and are unchanged (none exist today);
  - no REPORT.

  Rebuild the index with `--write-index` if speccheck asks.
- [x] Commit: `docs(spec): widget and shortcut words (r26, r27)`.

### Task 2: The widget model

**Files:** create `status/WidgetModel.kt`; strings (Task 2 row); test `status/WidgetModelTest.kt`
**Depends on:** none
**Provides:**
- `enum class WidgetTint { PRIMARY, MUTED, ERROR }`.
- `data class WidgetModel(val word: String, val line: String?, @DrawableRes val icon: Int, val tint: WidgetTint, val action: StateAction?, val opensApp: Boolean)`.
- `object WidgetModels { fun of(res: Resources, s: RunSnapshot): WidgetModel }`, following the choices above:

  | Case | Icon | Tint | Action |
  |---|---|---|---|
  | `serviceRunning` false | paused | MUTED | none, `opensApp` true |
  | RUNNING | running | PRIMARY | `buttonFor` |
  | SYNCING | syncing | PRIMARY | `buttonFor` |
  | RUNNING_ANYWAY | forced | PRIMARY | `buttonFor` |
  | PAUSED_BY_RULES | paused | MUTED | `buttonFor` |
  | PAUSED_BY_YOU | forced | PRIMARY | `buttonFor` |
  | STARTING | starting | MUTED | none |
  | STOPPED | fault | ERROR | OPEN_STATUS (its label "Open") |

  The reason line uses `RunReasons.shown` when there is a decision, and `RunReasons.forcedReason(state)` for the forced states when there is none.

- [x] Write `WidgetModelTest` first (`// SPEC:ui-design:R26`), with English resources:
  - `notRunning_syncthingNotRunning_opensApp`;
  - `running_upToDate_threeDevices`: "Running" / "Up to date · 3 devices" / PAUSE / PRIMARY;
  - `running_oneDevice_singular`;
  - `running_noDevices`;
  - `syncing_42_threeDevices`: "Syncing" / "42% · 3 devices";
  - `syncing_oneDevice_singular`: "42% · 1 device";
  - `pausedByRules_noWifi_glanceWord`: "Paused" / "No Wi-Fi" / RUN_ANYWAY / MUTED;
  - `pausedByYou_noDecision_yourChoice`: "Paused by you" / "You chose Pause" / FOLLOW_RULES;
  - `starting_noLine_noAction`;
  - `stopped_openStatus_error`;
  - `everyState_wordIsGlanceWord`.
- [x] Run `--tests *WidgetModelTest`. Expected: compilation fails (`Unresolved reference 'WidgetModels'`).
- [x] Implement, and add the Task 2 strings. Run the test, `ForkStringsItalianTest` and the resource check. Expected: pass, exit 0.
- [x] Commit: `feat(widget): the widget's words, icon and button per run state (r26)`.

### Task 3: Widget colours and size

**Files:**
- create `status/WidgetColours.kt`;
- change `res/values/colors_fork.xml`, and create `res/values-night/colors_fork.xml` (the `fork_widget_surface`, `fork_widget_on_surface`, `fork_widget_on_surface_variant`, `fork_widget_primary` and `fork_widget_error` colours, from `BrandScheme`);
- create `res/values/dimens_fork_widget.xml` (`fork_widget_radius` 16dp) and `res/values-v31/dimens_fork_widget.xml` (`@android:dimen/system_app_widget_background_radius`);
- test `status/WidgetColoursTest.kt`.

**Depends on:** none
**Provides:**
- `data class WidgetPalette(@ColorInt val surface: Int, val onSurface: Int, val onSurfaceVariant: Int, val primary: Int, val error: Int) { fun tint(t: WidgetTint): Int }`;
- `object WidgetColours`:
  - `fun palette(context: Context, dark: Boolean): WidgetPalette`, from `schemeFor(context, sourceFor(UiPrefs.useWallpaper(prefs, SDK_INT), allowWallpaper = true, SDK_INT), dark)`;
  - `fun brand(dark: Boolean): WidgetPalette`, from `BrandScheme`;
  - `fun of(scheme: ColorScheme): WidgetPalette`, the mapping both use, which the floors test drives with `WallpaperScheme.colorScheme(seed, dark, 0.5)`.
- `object WidgetLayouts { const val WIDE_MIN_DP = 250; fun isWide(minWidthDp: Int): Boolean }`.

- [x] Write `WidgetColoursTest` first:
  - `brandResources_matchBrandScheme` (`// SPEC:ui-design:R04`): read the `fork_widget_*` colours with Robolectric, without and with the `night` qualifier; each equals `WidgetColours.brand(dark)`.
  - `palette_textAndIcons_meetFloors` (`// SPEC:ui-design:R36`): in both modes, for the brand palette and for wallpaper schemes from three seeds, onSurface and onSurfaceVariant reach 7:1 and primary and error 3:1 on surface, with `Contrast.ratio`.
  - `isWide_threshold`: 249 is narrow, 250 and 400 are wide.
- [x] Run it. Expected: compilation fails.
- [x] Implement. Run the test and the resource check. Expected: pass.
- [x] Commit: `feat(widget): widget colours from the app's colour choice, and its size switch (r04, r26)`.

### Task 4: The widget

**Files:**
- create `status/RunStateWidget.kt` and `status/GlanceSurfaces.kt`;
- create the layouts `res/layout/fork_widget_wide.xml` and `fork_widget_narrow.xml`, the drawable `res/drawable/fork_widget_background.xml` (rounded shape, `fork_widget_surface`, `fork_widget_radius`) and `res/xml/fork_widget_info.xml`;
- strings (Task 4 rows);
- change `AndroidManifest.xml` (the receiver) and `SyncthingApp.java` (hook: `GlanceSurfaces.install(this)` in `onCreate`);
- test `status/RunStateWidgetTest.kt`.

**Depends on:** Tasks 2 and 3
**Provides:**
- **`fork_widget_info.xml`:**
  - `minWidth="110dp"`, `minHeight="40dp"`, `minResizeWidth="110dp"`;
  - `targetCellWidth="4"`, `targetCellHeight="1"`, `resizeMode="horizontal"`;
  - `widgetCategory="home_screen"`, `updatePeriodMillis="0"`;
  - `previewLayout="@layout/fork_widget_wide"`, `description="@string/fork_widget_description"`.
- **The receiver:** `.status.RunStateWidget`, `exported="true"` (the launcher requires it), with the `APPWIDGET_UPDATE` filter, the label `@string/fork_widget_label`, and the meta-data pointing to the info file.
- **The layouts:**
  - Each has a root with `fork_widget_background` and `android:clipToOutline="true"`.
  - The text part has the ids `fork_widget_icon`, `fork_widget_word` and `fork_widget_line`, and a tap on it opens Status. The line is a single line ending with an ellipsis.
  - **4 × 1:** the button is `fork_widget_button`, a text button at least 48 dp high.
  - **2 × 1:** the icon, the word and the line sit in one row, and the button is `fork_widget_button_icon`, an icon-only button 48 dp square whose content description is the label.
  - Text appearances come from the theme; no `textSize` literal (R07).
- **`class RunStateWidget : AppWidgetProvider`:**
  - `onUpdate` and `onAppWidgetOptionsChanged` call `draw`.
  - `companion fun views(context: Context, model: WidgetModel, wide: Boolean): RemoteViews` builds one layout:
    - It sets the texts, the icon, and the content description of the icon (the word, R06).
    - The button has `StateActionReceiver.pendingIntent(context, action)`, or is hidden when `action` is null.
    - The text part has a PendingIntent to `MainActivity` with `EXTRA_OPEN_STATUS`. When `opensApp` is set, it gets the launch intent instead.
    - From Android 12 it sets the colours with `setColorInt(id, "setTextColor", light, dark)`, the icon tint with `setColorStateList(id, "setImageTintList", …)`, and the background with `setColorStateList(root, "setBackgroundTintList", …)`. Both palettes come from `WidgetColours.palette(context, false/true)`.
    - Below Android 12 the colours come from the layout's `@color/fork_widget_*`.
  - `companion fun draw(context: Context, manager: AppWidgetManager, ids: IntArray)`:
    - From Android 12, `RemoteViews(mapOf(SizeF(110f, 40f) to narrow, SizeF(250f, 40f) to wide))`.
    - Below Android 12, one of the two layouts, by `WidgetLayouts.isWide(OPTION_APPWIDGET_MIN_WIDTH)`.
- **`object GlanceSurfaces`:**
  - `@JvmStatic fun install(context: Context)`, run once per process, adds a `LiveRunState` listener. On each snapshot it computes `WidgetModels.of`, and only when the model differs from the last one drawn, it calls `RunStateWidget.draw` for every widget id.
  - A preference listener on `UiPrefs.KEY_USE_WALLPAPER_COLOURS` redraws too.
  - Task 5 adds the shortcuts to the same object.

- [x] Write `RunStateWidgetTest` first (`// SPEC:ui-design:R26`). Apply `RunStateWidget.views(...)` to a Robolectric context and read the inflated views:
  - `wide_pausedByRules_wordLineButton`: "Paused", "No Wi-Fi" and a visible button "Run anyway";
  - `narrow_iconButton_labelInContentDescription`;
  - `starting_buttonHidden`;
  - `iconContentDescription_isWord` (`// SPEC:ui-design:R06`).
- [x] Also test `GlanceSurfaces` with Robolectric's `ShadowAppWidgetManager`, using a widget bound with `bindAppWidgetId`:
  - `sameModel_drawsOnce` and `newModel_redraws`. Feed snapshots through `LiveRunState`, and count the updates with a spy hook (`GlanceSurfaces.drawsForTest`).
- [x] Run them. Expected: compilation fails.
- [x] Implement, with the layouts, the info file, the manifest receiver, the `SyncthingApp` hook and the strings. Run the tests, `:app:compileDebugKotlin` and `:app:lintDebug`. Expected: pass, lint 0 errors.
- [x] Commit: `feat(widget): the home-screen widget follows the run state (r26)`.

### Task 5: Launcher shortcuts

**Files:**
- create `status/RunShortcuts.kt` and `status/ShortcutActivity.kt`;
- create the drawables `fork_ic_shortcut_run_anyway.xml` (Material `play_arrow`), `fork_ic_shortcut_pause.xml` (`pause`), `fork_ic_shortcut_follow_rules.xml` (`rule`), `fork_ic_shortcut_device_id.xml` (`qr_code`) and `fork_ic_shortcut_add_device.xml` (`qr_code_scanner`), 24 dp, with the path data from Material Icons (Apache 2.0);
- strings (Task 5 rows);
- change:
  - `AndroidManifest.xml`: `ShortcutActivity`, with `exported="false"`, `excludeFromRecents="true"`, `noHistory="true"` and a translucent no-display theme (`@android:style/Theme.Translucent.NoTitleBar`);
  - `status/GlanceSurfaces.kt`: republish on a force-choice change, and once in `install`;
  - `activities/MainActivity.java` (hook: `EXTRA_SHOW_DEVICE_ID` calls `showQrCodeDialog()`);
  - `activities/DeviceActivity.java` (hook: `EXTRA_SCAN_QR` starts the QR scanner once in `onCreate`, when the form is new);
- test `status/RunShortcutsTest.kt` and `status/ShortcutActivityTest.kt`.

**Depends on:** Task 4 (`GlanceSurfaces`)
**Provides:**
- **`object RunShortcuts`:**
  - `fun forForce(force: Int): List<StateAction>`, following the force-choice table above, always two actions;
  - `fun update(context: Context)` sets the dynamic shortcuts with `ShortcutManagerCompat.setDynamicShortcuts`, a no-op where `FEATURE_LEANBACK` is present:
    - the two run-state shortcuts from `forForce(<stored force>)`, ranks 0 and 1, ids `state_<ACTION>`;
    - then "Show device ID" (rank 2, id `device_id`) and "Add device" (rank 3, id `add_device`).
  - Each shortcut's intent is an explicit intent to `ShortcutActivity`, with the action `<applicationId>.SHORTCUT` and the extra `shortcut` set to its id. Its short label is the string, and its icon is `IconCompat.createWithResource`.
- **`class ShortcutActivity : Activity`** does its work in `onCreate`, then calls `finish()`:
  - Before onboarding is finished (use the same check the app's launcher activity uses to skip onboarding), it opens the onboarding.
  - `state_<ACTION>`:
    - it calls `StateButtons.perform(action, this)`;
    - for RUN_ANYWAY and FOLLOW_RULES while `!LiveRunState.current().serviceRunning`, it also starts `SyncthingService`, with `startForegroundService` from API 26.
  - `device_id` opens `MainActivity` with `MainActivity.EXTRA_SHOW_DEVICE_ID = true`.
  - `add_device` opens `DeviceActivity.createIntent(this)` with `DeviceActivity.EXTRA_SCAN_QR = true`.
  - An unknown id does nothing.

- [x] Write the tests first (`// SPEC:ui-design:R27`):
  - `RunShortcutsTest`:
    - `forForce_followRules_runAnywayAndPause`;
    - `forForce_runAnyway_pauseAndFollowRules`;
    - `forForce_pause_runAnywayAndFollowRules`;
    - `update_fourShortcuts_inOrder`: Robolectric's `ShortcutManager` holds four dynamic shortcuts, with their labels in order;
    - `update_onTv_publishesNone`.
  - `ShortcutActivityTest`:
    - `pause_storesForceStop_startsNothing`;
    - `runAnyway_appExited_startsService`: use `shadowOf(application).nextStartedService`;
    - `deviceId_opensMainWithExtra`;
    - `addDevice_opensDeviceFormWithScan`;
    - `beforeOnboarding_opensOnboarding`;
    - `unknown_doesNothing`.
- [x] Run them. Expected: compilation fails.
- [x] Implement, with the drawables, the manifest entry, the two hooks and the strings. Run the tests, `:app:compileDebugKotlin` and `:app:lintDebug`. Expected: pass, lint 0 errors.
- [x] Commit: `feat(shortcuts): launcher shortcuts follow the force choice (r27)`.

### Task 6: Device run

**Files:** none; results go in this plan's progress log
**Depends on:** Tasks 1 to 5, pushed as a PR, so CI builds the signed debug APK
**Provides:** the device acceptance of R26 and R27

- [x] Push `feat/widget-shortcuts` and open the PR against `haziaferi/syncthing-fork-fork` (owner's go-ahead first). Download the signed debug APK from CI. If Actions is down, build it locally as in step 4's device run.
- [x] Install it beside the release app on the LE2123 (Italian) and the A6013 (English), never over the release app. The owner does the onboarding and adds the widget to a home screen, since a launcher only lets the user place widgets.
- [x] Check, in light and dark:
  - **Widget at 4 × 1:**
    - each reachable state shows its word, line and button: Running, Paused by you, Follow rules, Paused by your rules (Wi-Fi off) and Running anyway;
    - with Wi-Fi off, it reads "Paused" with "No Wi-Fi" within 12 s;
    - the button does its action, and a tap on the text opens Status.
  - **Widget at 2 × 1:** the cut line, and the icon button with its TalkBack label.
  - **Exited app:** "Syncthing" / "Not running".
  - **Dark-mode switch:** the colours follow it.
  - **Shortcuts:**
    - a long press on the icon shows four shortcuts, and the run-state pair changes after each choice;
    - each run-state shortcut acts without opening a screen;
    - "Show device ID" opens the dialog, and "Add device" opens the form with the scanner.
- [x] Measure the widget's text and icon contrast on screenshots (R36): 7:1 for text, 3:1 for icons.
- [x] Restore the phones' settings. When the owner is done, uninstall the debug app and remove the widget, then log the results.

## Proof for the whole plan

- `:app:testDebugUnitTest :app:lintDebug` passes: 0 failures, the 10 host-only skips, lint 0 errors.
- `python .github/scripts/fork_resource_check.py --base origin/main` exits 0.
- speccheck on `ui-design` shows ASK only for R26 and R27, and no REPORT.
- `git diff origin/main --stat -- app/src/main/res/values*/strings.xml app/src/main/res/values*/themes.xml` prints nothing (R41).
- The upstream files changed are only the manifest, `SyncthingApp.java`, `MainActivity.java` and `DeviceActivity.java`.

## Progress
Baseline at 23cbd25b (worktree build-logs/wt-widget, branch feat/widget-shortcuts): 459 tests, 0 failures, 10 skipped; lint 0 errors. Owner: carry it out (2026-12-03). Mode: subagent, one implementer at a time.
Task 1: done — commit b5c2be95 — runner reviewed the spec diff (matches the plan's words and choices); speccheck 0 BLOCK, 2 ASK (R26, R27), 0 REPORT.
Task 2: done — commit a41ce578 — review approved; implementer: WidgetModelTest 13/13, ForkStringsItalianTest 5/5, resource check 0. Lows left open: 0 devices with completion ≥0 reads '· 0 devices' (same as the notification); no test for an empty reason list or the 100 cap.
Task 3: done — commit 90d71b37 — runner read the diff (matches the plan); implementer: WidgetColoursTest 5/5, theme tests + strings 56 pass. Low: palette() itself untested (its parts are).
Task 4: runner decided (2026-12-03): the three shortcut drawables move into Task 4, plus fork_ic_widget_open (open_in_new) for OPEN_STATUS on the 2 x 1 button; below Android 12 the icon tint is set with setColorFilter, and a configuration callback redraws on a dark-mode switch.
Task 4: committed 2eb3e920; review: Medium — redraw ran inside SyncthingService's lock; no test of the tap targets. Lows: narrow word not ellipsized, stale widget after process death, no redraw on locale change. Runner decision: minWidth 250dp so Android 8-11 also place it at 4 x 1. Fix round 1 started. Left for the device run: the Android 6-11 colour path and API 31-36 remotable tint calls.
Task 4: done — commits 2eb3e920, 3c375e55 — fix round checked by the runner (posted redraws with try/catch, redraw at install and on locale change, tap tests, minWidth 250dp, ellipsized narrow word); implementer: 101 status tests + strings pass, RunStateWidgetTest 13, lint 0 errors.
Task 5: committed 778f4b48; review approved (Lows only). Departures recorded: shortcut icons are five 48 dp badge drawables fork_ic_shortcut_*_icon (glyph in primary on a surface circle, 8.2:1 light, 8.8:1 dark) since Task 4's white glyphs are invisible on launcher badges; taskAffinity="" on ShortcutActivity and NEW_TASK for add device so no app screen comes forward; the onboarding check is copied from OnboardingActivity (private there). Small follow-up started: labels on language change, republish test, two service-start tests, log on rate limit, device-ID dialog dedupe.
Task 5: done — commits 778f4b48, 280269b8 — follow-up checked by the runner; implementer: RunShortcutsTest 7/7, ShortcutActivityTest 8/8, RunStateWidgetTest 13/13, lint 0 errors.
Full run at 280269b8: 505 tests, 0 failures, 10 skipped; lint 0 errors; resource check 0; strings.xml/themes.xml untouched; speccheck 0 BLOCK, 2 ASK (R26, R27), 0 REPORT; upstream files: manifest +21, SyncthingApp +4, DeviceActivity +6, MainActivity +10. Whole-branch review started.
Branch review: 0 Critical/High; M1 below Android 12 the icon colour is fixed at draw time, so after process death and a dark-mode switch it falls to ~1.7:1. Lows: onboarding check rewrites config on every tap; Add device with the app exited leaves the service unstarted; shortcuts republished on every dark-mode switch and start (rate limit); no-size-options launchers get 2x1. Fix round (M1, L1, L2, L4, L5) started. Left open: L3 a new wallpaper is followed only at the next state change; L6 Show device ID over a half-filled form; L7 200% text in a one-cell widget (v1 layout).
Branch fix 410376e8 checked by the runner (below Android 12 the icon is drawn from role-coloured, night-aware copies; onboarding check skipped while running; Run anyway/Follow rules always start the service; shortcuts republished only when the set changes; no-size launchers get 4x1). Full run at 410376e8: 512 tests, 0 failures, 10 skipped; lint 0 errors; resource check 0. Task 6 waits for the owner's go-ahead to push and open the PR.
Pushed feat/widget-shortcuts at 410376e8 and opened PR #22 (owner's go-ahead); CI started (Build App, Fork checks, CodeQL). Task 6 waits for the CI debug APK and the phones.
Task 6 phone run, CI APK of 410376e8 on LE2123 (Android 14, Italian) and A6013 (Android 11, English): states, Pause / Follow rules / Run anyway from the widget, text opens Status, exited "Non in esecuzione" with no button and a tap opens the app, Wi-Fi off gives "Paused · No Wi-Fi" 10.0 s after the drop (limit 12 s), light and dark contrast 7.69:1 or more on both, four shortcuts in both languages following the force choice, Show device ID, Add device (form and scanner; camera prompt declined). Found and fixed in 9d1d9ba9: below Android 12 the layout's muted tint painted over the role-coloured icon; the 4 x 1 Italian reason was cut (now wraps to two lines); the translucent shortcut activity repainted the navigation bar (now Theme.NoDisplay). 515 tests, 0 failures, 10 skipped; lint 0 errors; resource check 0.
Owner asked for a gap check before merging. CI APK of 9d1d9ba9 on both phones: A6013 icon now primary (#004872 light; after force-stop and a dark switch #68ccff, 8.79:1, every colour followed); Italian reason wraps. New gap: the 4 x 1 Italian word "In esecuzione comunque" was cut; fixed in ae506d53 (word may wrap, button side padding 8 dp); 515 tests, 0 failures, 10 skipped; lint 0 errors. PR description updated. Left: 4 x 1 check of ae506d53, 2 x 1 layout, 200% text, cleanup.
Owner asked whether the text could shrink to fit. Not done: R07 fixes the type scale and lets no screen set its own size, and shrinking would undo a user's larger text. Gap found instead: the widget's text took the launcher theme's sizes (reason 14 sp, R07 says 12 sp); fixed in 670552e4 with fixed platform styles (Body2 14 sp, Caption 12 sp, Button 14 sp). 516 tests, 0 failures, 10 skipped; lint 0 errors; resource check 0.
CI APK of 670552e4 (checks green) on both phones at 4 x 1: Italian word "In esecuzione comunque" and reason "Hai scelto Esegui comunque" each wrap to two lines, nothing cut; reason now smaller than the word; contrast word 13.92:1, reason 7.69:1 (LE2123 light), reason 8.12:1 (A6013 dark). At 200% text the 4 x 1 labelled button takes most of the width: the word breaks mid-word ("In es / ecu…") and the reason is cut on both phones. Font scale restored to 1.0. Left: 2 x 1 layout (owner resizes), owner's call on the 200% case, cleanup.
Owner chose to fix the 200% case before merge. 4423dc35: the 250 dp switch grows with the text scale (read through TypedValue, never below 250 dp); a text size change redraws; R26 and SPEC-history updated. 520 tests, 0 failures, 10 skipped; lint 0 errors; resource check 0. Pushed; waiting for CI, then the 200% and 2 x 1 phone checks.
CI APK of 4423dc35 on both phones. At 200% text the 4 x 1 widget now shows the narrow layout: "In esecuzione c…" / "Paused by y…" on one line and the icon button (8.25:1 light, 8.79:1 dark). Back at 100% the widget redrew to the 4 x 1 layout with no process restart (text size change redraws). Font scale restored to 1.0. Left: 2 x 1 resize check, cleanup.
2 x 1 check (owner resized both): icon, word and icon button on one line; the word is cut to "In ese…" (LE2123, about 147 dp wide) and "Pa…" (A6013, about 137 dp); no room for the reason. TalkBack reads the full word and the action label ("Segui le regole", "Follow rules"). Word contrast 13.92:1 light, 12.74:1 dark. Layout follows R26's 2 x 1 row as written; the cut word is the width limit (about 100 dp of icon, paddings and the 48 dp button).
Owner kept the 2 x 1 cut word as a v1 limit (listed in the PR's known limits). speccheck at 4423dc35: 0 BLOCK, 2 ASK (R26, R27, both owner-confirmed), 0 REPORT. PR description updated for 670552e4, 4423dc35 and 520 tests. Cleanup: both phones dark mode on, font scale 1.0, Wi-Fi on, debug build uninstalled (its widget went with it); the release app is untouched. Gap check done; PR #22 waits for the owner's merge decision.
Merged: PR #22 squash-merged as 7ce1b970 after every check passed at 4423dc35 (owner approved 2026-12-03); remote and local branch deleted, worktree removed.
Task 6: done (steps ticked) — the CI debug APKs of 410376e8, 9d1d9ba9, 670552e4 and 4423dc35 were installed in turn, as logged above; the debug app and its widget were removed at the end. The plan itself is committed through PR #23.
