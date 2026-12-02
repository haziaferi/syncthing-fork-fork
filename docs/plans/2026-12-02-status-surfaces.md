# Status and its system surfaces: implementation plan

**Goal:** every place that shows whether Syncthing runs (Status, the persistent notification, the Quick Settings tile and both Run conditions screens) uses step 2's one model. Each shows the R20 word, the R21 reasons and the R25 button. Status gains fault cards for a failed backup and for folder errors, and the 7-day backup notification (backup R17) is built.
**Approach:**
- **Live snapshot:** a fork-owned snapshot of the run state, `LiveRunState`, holds the service state, the last run decision, the sync progress and the force choice. The service, the monitor and the REST layer feed it, and every surface reads it.
- **Tested logic:** every word, state and action choice lives in small fork-owned Kotlin functions with unit tests. The Compose and XML code only draws what they return (as in step 3).
- **Upstream files (owner, 2026-12-02):** they get small hook edits only. Status and the tile become new fork classes. The old `StatusFragment` and `QuickSettingsTileForce` stay in the tree, unused.
- **Checking:** logic tests, then the owner's phones with the CI debug build.
**Stack:** Kotlin and Java (minSdk 23, compileSdk 37); Compose material3 1.4.0, material-icons-extended 1.7.8, `me.zhanghai.compose.preference`; JUnit 4, Robolectric 4.18.1 (`sdk = 37`), Truth.
**Spec:**
- `docs/specs/ui-design/SPEC.md`: rules R06, R16, R20, R21, R23, R24, R25, R34, R43, plus R17, R18, R36 and R41 for wording and floors;
- `docs/specs/run-conditions/SPEC.md`: R09 (the stop delay);
- `docs/specs/auto-config-backup/SPEC.md`: R17 (the 7-day notification).
**Carry out with:** `dev-engineering-suite:plan-runner`; tick each step as it is done.

## Applies to every task

- **Branch and worktree:** `feat/status-surfaces`, cut from `origin/main` at `efc576a5`, in the worktree `build-logs/wt-status`. The plan file stays in the main checkout, uncommitted.
- **Gradle:** from the worktree root in Git Bash, with `export IS_COPILOT=true ANDROID_HOME="$(cygpath -w "$LOCALAPPDATA/Android/Sdk")"`:
  - run it as `cmd //c "start /belownormal /b /wait gradlew.bat --no-daemon <tasks>" > ../<name>.log 2>&1`;
  - one build of this project at a time;
  - read results from `app/build/test-results/testDebugUnitTest/*.xml`, not the console.
- **Commits:**
  - conventional, lower case, scope `runstate`, `status`, `notification`, `tile`, `backup`, `runconditions` or `docs`;
  - `git commit -s`, ending with the `Co-Authored-By` line the session gives;
  - LF line endings only: check that `git ls-files --eol <files>` shows `i/lf` before each commit.
- **R41, fork-owned files:**
  - New code goes in `com.nutomic.syncthingandroid.runstate` (model and live snapshot), `com.nutomic.syncthingandroid.status` (the Status screen, the tile, the notification content) and `com.nutomic.syncthingandroid.backup` (the 7-day notification).
  - New strings go only in `res/values/strings_fork.xml` and `res/values-it/strings_fork.xml`, with the text in the String table below. Every English key gets its Italian line in the same commit.
  - New drawables are named `fork_ic_*`.
  - Upstream files change only where a task names them, and only as hooks of a few lines each. Upstream `res/values*/strings.xml` and the themes are not edited.
  - `StatusFragment.java`, `QuickSettingsTileForce.java` and `fragment_status.xml` stay in the tree, unused.
- **Wording:**
  - R17 and R18 apply: sentence case; no "please", "tap", "click", "!", ALL CAPS, emoji or arrows; "Wi-Fi".
  - Apostrophes are escaped as `\'`, and a literal `%` in a format string is `%%`.
  - The resource check enforces this in both string files.
- **Dates:** the same as step 3: `DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)` in the phone's locale and time zone. Tests fix `Locale.UK` and UTC and expect, for example, "20 Nov 2026, 09:14".
- **Tests:**
  - Kotlin, Robolectric, with `@RunWith(RobolectricTestRunner::class)` and `@Config(application = android.app.Application::class, sdk = [37])`.
  - Name tests `<what>_<expected>`, with `// SPEC:ui-design:Rnn` (or `run-conditions`, `auto-config-backup`) above every test that proves a rule.
  - Reuse the helpers in `app/src/test/java/com/nutomic/syncthingandroid/runstate/` and `backup/`, copying what is private.
- **What exists to build on:**
  - From step 2, `runstate/`:
    - `RunState.of(SyncthingService.State, forceButtonState: Int, syncCompletion: Int)`, with `word` and `glanceWord`;
    - `StateButtons.buttonFor(state)`, `StateButtons.perform(action, context)` and `StateAction.label`;
    - `RunReasons.shown(decision, state)`, `shortText` and `longText`.
  - From step 3, `backup/` and `backup/ui/`:
    - `AutoBackupPrefs.lastFailure(prefs)` and `KEY_LAST_SUCCESS`;
    - `AutoBackupStatus.isCurrent`, `failureRow` and `fixFor`;
    - the internal `openFixScreen(context, activity, action)` and `FixAction.opensAnotherScreen()` in `settings/backup/SettingsBackupScreen.kt`.
  - The backup screen opens with `SettingsActivity.EXTRA_START_DESTINATION = "ImportExport"`.
- **The force choice** is `Constants.PREF_BTNSTATE_FORCE_START_STOP` (0 follow rules, 1 Run anyway, 2 Pause). `RunConditionMonitor.ACTION_UPDATE_SHOULDRUN_DECISION`, sent through `LocalBroadcastManager`, applies a change.

## Already failing before this plan

None known. On `main` at `efc576a5`, PR #19's run gave 354 tests, 0 failures, 10 skipped (the symbolic-link and POSIX-rename tests this host cannot run); lint 0 errors. The runner re-runs `:app:testDebugUnitTest :app:lintDebug` once before Task 1 to confirm.

## Decisions taken with the owner (2026-12-02)

- **Upstream files:** new fork files with small hooks (see Approach).
- **Words the spec lacks:** this plan drafts them in the String table, in English and Italian, and Task 1 adds them to the spec. Approving the plan approves them.
- **The 7-day backup notification** (backup R17, R34) is built in this step.
- **Folder-error cards:** one card per folder whose status is "error" or that has pull errors, read from the folder status the app already polls. The action "Open folder" opens that folder.

## Choices made where the spec is silent (review with the plan)

- **Starting:** gets the `Icons.Outlined.HourglassEmpty` icon in the muted colour. R06 has no row for it; Task 1 adds one.
- **Stopped:** uses the fault icon (`ErrorOutline`, error colour).
- **The tile:**
  - Its label is the R20 glance word ("Paused" rather than "Paused by your rules"; R20 names the glance form).
  - From Android 10, its subtitle is the label of the button its tap performs, such as "Run anyway".
  - It is active while Syncthing runs, inactive while paused, and unavailable while starting.
  - With the app exited, it reads "Syncthing" with the subtitle "Not running", and a tap opens the app.
- **The notification:**
  - **Text by state:**

    | State | Text |
    |---|---|
    | Running with no device connected | "No devices connected" |
    | Syncing | the title "Syncing · 42%" and the text "3 devices connected" |
    | Running anyway while transferring | the short reason with progress: "You chose Run anyway · 42%" (owner, 2026-11-27) |
    | Stopped | "Open Status to see why." |
    | Starting | none |

  - **Lock screen:** its public version is the word alone. Both persistent channels use private lock-screen visibility, which also fixes `NotificationHandler.java:74`, where the waiting channel's visibility is set on the wrong channel.
- **Status's backup card (R34):**
  - It shows while `AutoBackupStatus.failureRow` returns a row, that is, while a failure is current.
  - It reads "Backup failed" with the reason as a sentence and the last good backup, or "Automatic backup is off" for a removed password.
  - Its action is the R30 fix. "Change folder" and "Set password" open the backup screen, because their dialogs live there.
- **The 7-day notification:**
  - **When it shows:** the feature is on, a change is waiting, and the last good backup (or, if there was none, the first waiting change) is 7 days old or more.
  - **Its text:** the current failure's reason as a sentence, or "Changes are waiting to be backed up." when no failure is current.
  - **When it is checked:** after each backup job run, when a change is noted, and when the service starts.
  - **Where it appears:** the existing "Other notifications" channel, with id 20.
  - **Its actions:** a tap opens the backup screen. The R30 fix's label is its action whenever a failure is current.
- **R43's card:**
  - It shows the word, then " · " and the first shown short reason, or the word alone when no reason shows.
  - On the per-object screen:
    - while the app runs, the card shows the object's own decision: "Running", or "Paused by your rules" with the object's first stopping reason;
    - otherwise it shows the app's state.
  - The per-object screen saves each change at once, so the card follows it, rather than saving only when the screen is left.
- **Details on Status:** the same values as today's Status, with fork labels in sentence case:
  - uptime, as today's "%dd %02dh %02dm";
  - memory;
  - download and upload, as today's rate and total;
  - announce servers, as "2 of 3 connected".

## Cases to watch

- **No run decision yet** (the monitor isn't created, or the service is still starting): Status shows the state with no reasons, or `MONITOR_NOT_LOADED` and its "Restart app" action when the service is ACTIVE or DISABLED with no decision (Task 6).
- **Force choice while the service has not caught up:** after "Pause" the snapshot is Paused by you at once, and the tile, notification and Status buttons read "Follow rules" (Task 2).
- **The app exited** (no service): the tile reads "Not running"; no persistent notification (Task 5).
- **Syncing with no devices left** (completion -1 after a disconnect): "Running" with "No devices connected", not "Syncing · -1%" (Task 3).
- **Progress at 0% and 99%:** "Syncing · 0%" is shown; 100 counts as up to date (Task 3).
- **One device:** "Up to date · 1 device" (plural, Task 3).
- **Backup failure older than the last good backup:** no card and no 7-day notification text from it (Tasks 7, 8).
- **No good backup ever, feature on, change waiting 7 days:** the notification counts from the first waiting change (Task 8).
- **Feature off:** no 7-day notification, and any shown one is cancelled (Task 8).
- **A good backup arrives:** the 7-day notification goes away (Task 8).
- **Folder with an empty label:** the card title is the folder id (Task 9).
- **Folder with both an error and pull errors:** one card, the error text first (Task 9).
- **Per-object screen opened with no readable name:** the title falls back to the id without its prefix (Task 11).
- **Run conditions change while the app runs:** the app-wide card changes within the stop delay (10 s) plus 2 s, because the monitor now re-decides on a run-condition preference change (Tasks 2, 11).
- **Lock screen:** the public notification holds the word only, with no device count or folder names (Task 4).
- **Italian:** the key-parity and placeholder checks apply to every new key. The short reasons keep their 48-character limit (step 2's test).

## Questions for you

None open. Review the choices above and the String table: approving the plan approves them.

## String table

Each key is added by the task in the last column, English and Italian together. `%1$s` is a word, a reason, a date or a name; `%1$d` and `%2$d` are counts.

| Key | English | Italian | Task |
|---|---|---|---|
| `fork_state_with_reason` | `%1$s · %2$s` | `%1$s · %2$s` | 3 |
| `fork_notification_progress` | `%1$s · %2$d%%` | `%1$s · %2$d%%` | 3 |
| `fork_notification_up_to_date` (plural: one / other) | `Up to date · %d device` / `Up to date · %d devices` | `Aggiornato · %d dispositivo` / `Aggiornato · %d dispositivi` | 3 |
| `fork_notification_devices_connected` (plural: one / other) | `%d device connected` / `%d devices connected` | `%d dispositivo connesso` / `%d dispositivi connessi` | 3 |
| `fork_notification_no_devices` | `No devices connected` | `Nessun dispositivo connesso` | 3 |
| `fork_notification_stopped_text` | `Open Status to see why.` | `Apri Stato per vedere il motivo.` | 3 |
| `fork_tile_app_label` | `Syncthing` | `Syncthing` | 5 |
| `fork_tile_not_running` | `Not running` | `Non in esecuzione` | 5 |
| `fork_status_details` | `Details` | `Dettagli` | 10 |
| `fork_status_uptime` | `Uptime` | `Tempo di attività` | 10 |
| `fork_status_memory` | `Memory` | `Memoria` | 10 |
| `fork_status_download` | `Download` | `Download` | 10 |
| `fork_status_upload` | `Upload` | `Upload` | 10 |
| `fork_status_announce` | `Announce servers` | `Server di annuncio` | 10 |
| `fork_status_announce_value` | `%1$d of %2$d connected` | `%1$d di %2$d connessi` | 10 |
| `fork_status_backup_failed` | `Backup failed` | `Backup non riuscito` | 7 |
| `fork_status_backup_off` | `Automatic backup is off` | `Backup automatico disattivato` | 7 |
| `fork_status_backup_reason_no_storage` | `No storage access.` | `Nessun accesso alla memoria.` | 7 |
| `fork_status_backup_reason_folder` | `Can\'t write to the backup folder.` | `Impossibile scrivere nella cartella dei backup.` | 7 |
| `fork_status_backup_reason_space` | `Phone storage is full.` | `La memoria del telefono è piena.` | 7 |
| `fork_status_backup_reason_check` | `The backup failed its check.` | `Il backup non ha superato la verifica.` | 7 |
| `fork_status_backup_reason_retention` | `Old backups couldn\'t be removed.` | `Non è stato possibile rimuovere i backup vecchi.` | 7 |
| `fork_status_backup_reason_password` | `No password is set.` | `Nessuna password impostata.` | 7 |
| `fork_status_backup_last_good` | `Last good backup %1$s.` | `Ultimo backup riuscito: %1$s.` | 7 |
| `fork_status_backup_none_good` | `No good backup yet.` | `Ancora nessun backup riuscito.` | 7 |
| `fork_backup_overdue_title` | `No backup for 7 days` | `Nessun backup da 7 giorni` | 8 |
| `fork_backup_overdue_waiting` | `Changes are waiting to be backed up.` | `Ci sono modifiche in attesa di backup.` | 8 |
| `fork_status_folder_error` | `Can\'t sync: %1$s` | `Impossibile sincronizzare: %1$s` | 9 |
| `fork_status_folder_pull_errors` (plural: one / other) | `%d file couldn\'t sync` / `%d files couldn\'t sync` | `%d file non sincronizzato` / `%d file non sincronizzati` | 9 |
| `fork_action_open_folder` | `Open folder` | `Apri la cartella` | 9 |
| `fork_run_conditions_for` | `Run conditions: %1$s` | `Condizioni di funzionamento: %1$s` | 11 |

`fork_action_exit` is not added: the notification keeps upstream's `R.string.exit` ("Exit").

---

### Task 1: Spec changes for the drafted words and choices

**Files:** change `docs/specs/ui-design/SPEC.md`, `docs/specs/ui-design/SPEC-history.md`, `docs/specs/auto-config-backup/SPEC.md`, `docs/specs/auto-config-backup/SPEC-history.md`
**Depends on:** none
**Provides:** the rule text later tasks build to

- [x] Edit the spec rules as follows. The words come from the String table; the choices from "Choices made where the spec is silent".
  - **ui-design R06:** add the row "starting | `Icons.Outlined.HourglassEmpty` | muted".
  - **ui-design R23:**
    - Add a Values row for the folder card: title is the folder label or id; text "Can't sync: …" or "N files couldn't sync"; action "Open folder".
    - Add a details row: "Uptime", "Memory", "Download", "Upload", "Announce servers" with "2 of 3 connected".
  - **ui-design R24:** add a Values table with the notification text per state, the lock-screen public version (the word only), and private visibility on both persistent channels.
  - **ui-design R25:** add the tile's glance-word label, its subtitle (the button label, Android 10 and later), its active, inactive and unavailable states, and the "Syncthing" / "Not running" case.
  - **ui-design R34:**
    - Add the card's reason sentences and "Automatic backup is off" for a removed password.
    - Add the notification's waiting text and when it counts 7 days.
    - "Change folder" and "Set password" open the backup screen.
  - **ui-design R16:** the title reads "Run conditions: <name>", falling back to the id.
  - **ui-design R43:** the card format "word · short reason", and the per-object rule.
  - **auto-config-backup R17:** the notification row gains when the 7 days are counted (from the last good backup, or from the first waiting change if none), and the text when no failure is current.
- [x] Add one history line per changed rule: `2026-12-02 · Rnn · changed · <what> · owner`. Change each changed rule's `Since:` line to `2026-12-02 · owner · <what>`.
- [x] Run speccheck on both specs: `SC=$(ls -d ~/.claude/plugins/cache/*/dev-engineering-suite/*/skills/project-spec-writer/scripts/speccheck.py | sort -V | tail -1); python "$SC" docs/specs/ui-design/SPEC.md --base origin/main`, and the same for `auto-config-backup`. Expected:
  - ASK lines only for the changed rules;
  - BLOCK lines only where a changed rule's citing test is unchanged; later tasks touch those tests, and the runner settles any left at the end;
  - no REPORT lines. Rebuild the acceptance index with `--write-index` if speccheck asks.
- [x] Commit: `docs(spec): status, notification, tile and backup notice words (r16, r23-r25, r34, r43)`.

### Task 2: The live run state

**Files:**
- create `runstate/RunSnapshot.kt` and `runstate/LiveRunState.kt`;
- change `service/RunConditionMonitor.java` (fork-modified), and add hooks in `service/SyncthingService.java` and `service/RestApi.java`;
- test `runstate/LiveRunStateTest.kt` and `service/RunConditionMonitorPrefsTest.kt`.

**Depends on:** none
**Provides:**
- `data class RunSnapshot(val serviceRunning: Boolean, val state: RunState, val decision: RunConditionEvaluator.Decision?, val syncCompletion: Int, val onlineDevices: Int)`. `serviceRunning` is false when no `SyncthingService` exists (the app exited); `state` is then `STOPPED` but surfaces show "Not running".
- `object LiveRunState`:
  - `val snapshot: StateFlow<RunSnapshot>`;
  - `@JvmStatic fun current(): RunSnapshot`;
  - `@JvmStatic fun addListener(l: (RunSnapshot) -> Unit)` and `removeListener(l)`, called on the main thread;
  - inputs, each recomputing `state` with `RunState.of` and notifying only when the snapshot changed:
    - `@JvmStatic fun onServiceState(state: SyncthingService.State)`;
    - `@JvmStatic fun onServiceGone()`;
    - `@JvmStatic fun onDecision(decision: Decision)`;
    - `@JvmStatic fun onCompletion(completion: Int, onlineDevices: Int)`;
    - `@JvmStatic fun onForceChoice(force: Int)`.
  - The initial value is `serviceRunning = false`, STOPPED, no decision, completion -1, 0 devices.
- `RunConditionMonitor`:
  - keeps the last `Decision` and calls `LiveRunState.onDecision` from `decideShouldRun()`;
  - gains `static boolean isRunConditionKey(String key)`: true for every app-wide run-condition preference key that the app-wide screen writes, and for keys starting with `Constants.PREF_OBJECT_PREFIX_FOLDER` or `PREF_OBJECT_PREFIX_DEVICE`;
  - registers a `SharedPreferences` listener that calls `updateShouldRunDecision()` when `isRunConditionKey(key)` is true, and unregisters it in `shutdown()`;
  - calls `LiveRunState.onForceChoice` when `PREF_BTNSTATE_FORCE_START_STOP` changes.
- Hooks:
  - `SyncthingService.onServiceStateChange` calls `LiveRunState.onServiceState(newState)`;
  - `SyncthingService.onCreate` calls `LiveRunState.onForceChoice(<pref>)`, and `onDestroy` calls `LiveRunState.onServiceGone()`;
  - `RestApi.onTotalSyncCompletionChange` calls `LiveRunState.onCompletion(completion, onlineDeviceCount)`.

- [x] Write the tests first:
  - `LiveRunStateTest`:
    - `initial_isNotRunning`;
    - `serviceActive_followRules_isRunning`;
    - `forceStop_whileStillActive_isPausedByYou` (`// SPEC:ui-design:R25`);
    - `completion42_isSyncing`;
    - `completionMinusOne_isRunningNotSyncing`;
    - `serviceGone_isNotRunning`;
    - `sameInput_notifiesOnce`;
    - `decision_isKeptInSnapshot`.
    - Each test resets the singleton with an `internal fun resetForTest()`.
  - `RunConditionMonitorPrefsTest`:
    - `isRunConditionKey_appWideKeys` (`// SPEC:ui-design:R43`): for `PREF_RUN_ON_MOBILE_DATA`, `PREF_RUN_ON_WIFI`, `PREF_RUN_ON_METERED_WIFI`, `PREF_POWER_SOURCE`, `PREF_RUN_ON_TIME_SCHEDULE`, and the object prefix keys;
    - `isRunConditionKey_otherKeys_false`: for `PREF_APP_THEME` and `backup_password`.
- [x] Run `:app:testDebugUnitTest --tests '*LiveRunStateTest' --tests '*RunConditionMonitorPrefsTest'`. Expected: compilation fails with `Unresolved reference 'LiveRunState'`.
- [x] Implement and add the hooks. Run the two tests, `RunConditionEvaluatorTest`, the `runstate` tests and `:app:compileDebugKotlin`. Expected: all pass.
- [x] Commit: `feat(runstate): a live run-state snapshot for every surface (r20, r43)`.

### Task 3: Notification words

**Files:** create `status/NotificationContent.kt`; strings (Task 3 rows); test `status/NotificationContentTest.kt`
**Depends on:** Task 2 (`RunSnapshot`)
**Provides:**
- `data class NotificationContent(val title: String, val text: String?, val action: StateAction?, val publicTitle: String)`;
- `object NotificationContents { fun of(res: Resources, s: RunSnapshot): NotificationContent }`:

  | State | Title | Text |
  |---|---|---|
  | RUNNING, completion 100 | `state.word` | plural `fork_notification_up_to_date` with `onlineDevices` |
  | RUNNING, completion -1 | `state.word` | `fork_notification_no_devices` |
  | SYNCING | `fork_notification_progress` (word, completion) | plural `fork_notification_devices_connected` |
  | PAUSED_BY_RULES or PAUSED_BY_YOU | `state.word` | the first `RunReasons.shown` short text, or null |
  | RUNNING_ANYWAY | `state.word` | the short reason, with `fork_notification_progress` when completion is in 0..99 |
  | STARTING | `state.word` | null |
  | STOPPED | `state.word` | `fork_notification_stopped_text` |

  `action` is `StateButtons.buttonFor(state)`; `publicTitle` is `res.getString(state.word)`.

- [x] Write `NotificationContentTest` first (`// SPEC:ui-design:R24`), each with English resources:
  - `running_upToDate_threeDevices`: "Running" / "Up to date · 3 devices" / PAUSE;
  - `running_oneDevice_singular`: "Up to date · 1 device";
  - `running_noDevices`: "No devices connected";
  - `syncing_42`: "Syncing · 42%" / "3 devices connected";
  - `syncing_0_isShown`;
  - `pausedByRules_onMobileData`: "Paused by your rules" / "On mobile data" / RUN_ANYWAY;
  - `runningAnyway_syncing`: "You chose Run anyway · 42%" / FOLLOW_RULES;
  - `starting_noTextNoAction`;
  - `stopped_openStatus`: "Open Status to see why." / OPEN_STATUS;
  - `publicTitle_isWordOnly`: for every state, `publicTitle` contains no digit and no device count.
- [x] Run `--tests '*NotificationContentTest'`. Expected: compilation fails (`Unresolved reference 'NotificationContents'`).
- [x] Implement; add the Task 3 strings. Run the test, `ForkStringsItalianTest` and the resource check. Expected: pass, exit 0.
- [x] Commit: `feat(notification): run-state words for the persistent notification (r24)`.

### Task 4: Notification wiring

**Files:**
- create `status/StateActionReceiver.kt`;
- change `service/NotificationHandler.java` (hook) and `AndroidManifest.xml` (receiver);
- change `activities/MainActivity.java` (hook: `EXTRA_OPEN_STATUS` selects the Status tab);
- test `status/StateActionReceiverTest.kt` and `status/PersistentNotificationTest.kt`.

**Depends on:** Task 3
**Provides:**
- `class StateActionReceiver : BroadcastReceiver`:
  - `companion fun intent(context: Context, action: StateAction): Intent`, with the action `<applicationId>.STATE_ACTION` and the extra `action` set to `action.name`;
  - `onReceive` calls `StateButtons.perform(action, context)`.
  - It is registered in the manifest with `exported="false"`.
- `MainActivity.EXTRA_OPEN_STATUS` (`public static final String`). When it is true, the pager shows the Status page.
- `NotificationHandler.updatePersistentNotification(...)` builds its content from `NotificationContents.of(res, LiveRunState.current())`:
  - `setContentTitle(title)` and `setContentText(text)`;
  - the R25 button first, as a `PendingIntent.getBroadcast` to `StateActionReceiver`, or for `OPEN_STATUS` a `PendingIntent.getActivity` of MainActivity with `EXTRA_OPEN_STATUS`; then the existing "Exit" action;
  - `setVisibility(VISIBILITY_PRIVATE)` with `setPublicVersion` holding `publicTitle` only.
  - Both persistent channels use `VISIBILITY_PRIVATE`, which fixes line 74's wrong channel.
  - Everything else (ids, channels, foreground handling) stays as it is.
- `LiveRunState` changes trigger `updatePersistentNotification`. The service registers a listener in `onCreate` and removes it in `onDestroy`, posting the update on its handler.

- [x] Write the tests first:
  - `StateActionReceiverTest.pause_writesForceStop` (`// SPEC:ui-design:R25`): send the PAUSE intent; the pref is 2, and a local broadcast `ACTION_UPDATE_SHOULDRUN_DECISION` was sent (capture with a registered `LocalBroadcastManager` receiver).
  - `StateActionReceiverTest.unknownExtra_doesNothing`.
  - `PersistentNotificationTest` (`// SPEC:ui-design:R24`): build through a `NotificationHandler` with a fake service in state DISABLED and a snapshot paused on mobile data. Read the posted notification with Robolectric's `ShadowNotificationManager` and check:
    - the title is "Paused by your rules" and the text is "On mobile data";
    - action 0 is labelled "Run anyway" and action 1 "Exit";
    - `publicVersion`'s title is "Paused by your rules" and its text is null;
    - the visibility is PRIVATE.
    - If a fake `SyncthingService` cannot be built in Robolectric, extract the builder into a package-level function `buildPersistent(context, content, running): Notification` and test that instead; say so in the report.
- [x] Run the two tests. Expected: compilation fails (`Unresolved reference 'StateActionReceiver'`).
- [x] Implement. Run the two tests and `:app:compileDebugKotlin`. Expected: pass.
- [x] Commit: `feat(notification): state button, words and lock-screen privacy (r24, r25)`.

### Task 5: The Quick Settings tile

**Files:**
- create `status/RunStateTile.kt` and `status/TileModel.kt`;
- create the drawables `fork_ic_state_running.xml` (CheckCircle), `fork_ic_state_syncing.xml` (Sync), `fork_ic_state_paused.xml` (PauseCircle), `fork_ic_state_forced.xml` (BackHand), `fork_ic_state_starting.xml` (HourglassEmpty) and `fork_ic_state_fault.xml` (ErrorOutline). These are 24 dp Material outlined icons with `android:fillColor="#FFFFFFFF"`; take the path data from Material Icons (Apache 2.0).
- change `AndroidManifest.xml`: the Force tile's `<service>` now names `.status.RunStateTile`, keeping the label `@string/fork_tile_app_label`, the icon `@drawable/fork_ic_state_running` and the permission;
- strings (Task 5 rows);
- test `status/TileModelTest.kt`.

**Depends on:** Task 2
**Provides:**
- `data class TileModel(val label: String, val subtitle: String?, val state: Int /* Tile.STATE_* */, @DrawableRes val icon: Int, val action: StateAction?, val opensApp: Boolean)`;
- `object TileModels { fun of(res: Resources, s: RunSnapshot): TileModel }`:

  | Case | Label | Subtitle | Tile state | Icon | Action |
  |---|---|---|---|---|---|
  | `serviceRunning` false | `fork_tile_app_label` | `fork_tile_not_running` | INACTIVE | – | `opensApp` true |
  | RUNNING | glance word | button label | ACTIVE | running | from `buttonFor` |
  | SYNCING | glance word | button label | ACTIVE | syncing | from `buttonFor` |
  | RUNNING_ANYWAY | glance word | button label | ACTIVE | forced | from `buttonFor` |
  | PAUSED_BY_RULES | glance word | button label | INACTIVE | paused | from `buttonFor` |
  | PAUSED_BY_YOU | glance word | button label | INACTIVE | forced | from `buttonFor` |
  | STARTING | glance word | none | UNAVAILABLE | starting | none |
  | STOPPED | glance word | "Open" | INACTIVE | fault | `opensApp` true |

- `class RunStateTile : TileService`:
  - `onStartListening` adds a `LiveRunState` listener and draws `TileModels.of`; `onStopListening` removes the listener;
  - `onClick` performs `action` with `StateButtons.perform`, or opens MainActivity with `EXTRA_OPEN_STATUS` through `startActivityAndCollapse`. On API 34 and later it uses the `PendingIntent` overload; below that, the `Intent` one.
  - `LiveRunState` changes also call `TileService.requestListeningState(context, ComponentName(context, RunStateTile::class.java))` (API 24 and later; guarded), so the tile refreshes while the panel is closed.

- [x] Write `TileModelTest` first (`// SPEC:ui-design:R25`):
  - `notRunning_opensApp`;
  - `running_pauseSubtitle_active`;
  - `pausedByRules_runAnyway_inactive`: label "Paused", subtitle "Run anyway";
  - `pausedByYou_followRules`;
  - `starting_unavailable_noAction`;
  - `stopped_opensApp_open`;
  - `everyState_labelIsGlanceWord`.
- [x] Run it. Expected: compilation fails.
- [x] Implement, with the drawables, the manifest change and the strings. Run the test, `:app:compileDebugKotlin` and `:app:lintDebug` (manifest). Expected: pass; lint 0 errors.
- [x] Commit: `feat(tile): the quick settings tile follows the state button (r25)`.

### Task 6: The run-state card

**Files:** create `status/RunStateCard.kt` (model and composable); test `status/RunStateCardTest.kt`
**Depends on:** Task 2
**Provides:**
- `data class RunStateCardModel(val icon: ImageVector, val colourRole: StateColour, val word: String, val reasons: List<String>, val oneLine: String, val action: StateAction?, val reasonAction: Int? /* @StringRes, e.g. Turn on location */)`, with `enum class StateColour { PRIMARY, MUTED, WARNING, ERROR }`.
- `object RunStateCards`:
  - `fun of(res: Resources, s: RunSnapshot): RunStateCardModel`:
    - `reasons` are the long texts of `RunReasons.shown`;
    - `oneLine` is `fork_state_with_reason` (word, first short text), or the word alone;
    - when the snapshot's state is RUNNING, SYNCING or PAUSED_BY_RULES and `decision` is null, `reasons` is the long text of `MONITOR_NOT_LOADED`, and `reasonAction` is its "Restart app".
  - `fun forObject(res: Resources, s: RunSnapshot, objectDecision: Decision): RunStateCardModel`:
    - when `s.state` is RUNNING or SYNCING, the state is the app's state if `objectDecision.shouldRun`, otherwise PAUSED_BY_RULES;
    - the reasons come from `RunReasons.shown(objectDecision, thatState)`;
    - in every other state it equals `of(res, s)`.
  - The icon and colour come from R06 (see Task 1's starting row).
- `@Composable fun RunStateCard(model: RunStateCardModel, full: Boolean, onAction: (StateAction) -> Unit, onReasonAction: (Int) -> Unit)`:
  - `full = true` is Status's card: icon, word, each reason as a paragraph, and the button;
  - `full = false` is R43's one-line card: icon and `oneLine`.
  - Both use `LocalStatusColors`, and the icon has the word as its content description (R06).

- [x] Write `RunStateCardTest` first:
  - `pausedOnMobileData_oneLine` (`// SPEC:ui-design:R43`): "Paused by your rules · On mobile data";
  - `running_onWifi_oneLine`: "Running · On Wi-Fi";
  - `full_pausedByRules_longReasonAndRunAnyway` (`// SPEC:ui-design:R23`): the reason "Mobile data is connected, and you haven't allowed it." and the action RUN_ANYWAY;
  - `noDecision_whileActive_monitorNotLoaded`: the action "Restart app";
  - `starting_hourglass_muted` (`// SPEC:ui-design:R06`);
  - `stopped_errorOutline_error`;
  - `forObject_objectPaused_whileAppRuns`: "Paused by your rules · On mobile data";
  - `forObject_appPausedByYou_showsAppState`.
- [x] Run it. Expected: compilation fails.
- [x] Implement. Run the test and `:app:compileDebugKotlin`. Expected: pass.
- [x] Commit: `feat(status): the run-state card (r06, r23, r43)`.

### Task 7: The backup fault card

**Files:** create `status/BackupFault.kt`; strings (Task 7 rows); test `status/BackupFaultTest.kt`
**Depends on:** none
**Provides:**
- `data class FaultCard(val title: String, val text: String, val actionLabel: String, val action: FaultAction)`;
- `sealed interface FaultAction` with:
  - `data class BackupFix(val fix: FixAction)`;
  - `data class OpenFolder(val folderId: String)` (Task 9 uses it).
- `object BackupFault`:
  - `fun card(res: Resources, lastSuccess: Long, failure: AutoBackupPrefs.Failure?, locale: Locale = Locale.getDefault(), zone: TimeZone = TimeZone.getDefault()): FaultCard?`. It returns null unless `AutoBackupStatus.failureRow(lastSuccess, failure)` is non-null.
    - The title is `fork_status_backup_off` for PASSWORD_REMOVED, otherwise `fork_status_backup_failed`.
    - The text is `reasonSentence`, a space, then `fork_status_backup_last_good` with the date, or `fork_status_backup_none_good` when `lastSuccess` is 0.
    - The action is `BackupFix(AutoBackupStatus.fixFor(reason))`, with the fix's label.
  - `fun reasonSentence(res: Resources, reason: FailureReason): String` (the `fork_status_backup_reason_*` rows), used by Task 8 too.

- [x] Write `BackupFaultTest` first (`// SPEC:ui-design:R34`), each with `Locale.UK` and UTC:
  - `noStorage_matchesR34`: "Backup failed" / "No storage access. Last good backup 20 Nov 2026, 09:14." / "Allow storage access";
  - `failureOlderThanSuccess_noCard`;
  - `noFailure_noCard`;
  - `passwordRemoved_automaticBackupIsOff`: "Automatic backup is off" / "No password is set. …" / "Set password";
  - `neverSucceeded_noGoodBackupYet`;
  - `everyReason_hasASentence`, over all `FailureReason` values.
- [x] Run it. Expected: compilation fails.
- [x] Implement; add the Task 7 strings. Run the test, `ForkStringsItalianTest` and the resource check. Expected: pass.
- [x] Commit: `feat(status): the backup fault card (r34)`.

### Task 8: The 7-day backup notification

**Files:**
- create `backup/BackupOverdue.kt`;
- add hooks in `backup/AutoBackupJob.java` (after a run), `backup/AutoBackupScheduler.java` (`noteChange`) and `service/SyncthingService.java` (`onCreate`);
- strings (Task 8 rows);
- test `backup/BackupOverdueTest.kt`.

**Depends on:** Task 7 (`BackupFault.reasonSentence`)
**Provides:**
- `object BackupOverdue`:
  - `const val NOTIFICATION_ID = 20`;
  - `const val OVERDUE_MS = 7 * 24 * 60 * 60 * 1000L`;
  - `fun due(enabled: Boolean, lastSuccess: Long, pendingChangeAt: Long, now: Long): Boolean`: true when `enabled`, `pendingChangeAt > 0`, and `now - (if (lastSuccess > 0) lastSuccess else pendingChangeAt) >= OVERDUE_MS`;
  - `fun text(res: Resources, lastSuccess: Long, failure: Failure?): String`: `BackupFault.reasonSentence` when `AutoBackupStatus.isCurrent(lastSuccess, failure)`, otherwise `fork_backup_overdue_waiting`;
  - `@JvmStatic fun check(context: Context, clock: Clock)`:
    - when `due`, posts the notification on `NotificationHandler.CHANNEL_INFO` (make the constant package-visible or copy its value `"02_syncthing_notifications"`) with:
      - the title `fork_backup_overdue_title` and the text from `text`;
      - a content intent opening `SettingsActivity` with `EXTRA_START_DESTINATION = "ImportExport"`;
      - when a failure is current, one action with the fix's label: ALLOW_STORAGE, OPEN_STORAGE_SETTINGS and OPEN_LOG open their screen directly; the others open the backup screen;
    - otherwise it cancels `NOTIFICATION_ID`.
    - It reads `AutoBackupPrefs.isEnabled`, `KEY_LAST_SUCCESS`, `lastFailure` and `AutoBackupScheduler.pendingChangeAt`.
- The hooks call `BackupOverdue.check(context, Clock.SYSTEM)`.

- [x] Write `BackupOverdueTest` first (`// SPEC:auto-config-backup:R17`):
  - `due_sevenDaysAfterLastSuccess_withChange`;
  - `notDue_sixDays`;
  - `notDue_noChangeWaiting`;
  - `notDue_featureOff`;
  - `due_neverSucceeded_countsFromFirstChange`;
  - `text_currentFailure_isReasonSentence` (`// SPEC:ui-design:R34`): "No storage access.";
  - `text_noCurrentFailure_waiting`;
  - `check_postsThenCancelsAfterGoodBackup`, with Robolectric's `ShadowNotificationManager`: due, then posted with the title "No backup for 7 days"; then record a success and `check` again, and it is cancelled.
- [x] Run it. Expected: compilation fails.
- [x] Implement, with the hooks and the strings. Run the test, the `backup` tests and the resource check. Expected: pass.
- [x] Commit: `feat(backup): the 7-day backup notification (r34, backup r17)`.

### Task 9: Folder fault cards

**Files:** create `status/FolderFaults.kt`; strings (Task 9 rows); test `status/FolderFaultsTest.kt`
**Depends on:** Task 7 (`FaultCard`, `FaultAction.OpenFolder`)
**Provides:**
- `object FolderFaults { fun cards(res: Resources, folders: List<Folder>, statusOf: (String) -> FolderStatus?): List<FaultCard> }`:
  - one card per folder whose status has `state == "error"`, a non-empty `error`, or `pullErrors > 0`;
  - the title is `folder.label`, or `folder.id` when the label is blank;
  - the text is `fork_status_folder_error` with `error` when `error` is non-empty, otherwise the plural `fork_status_folder_pull_errors` with `pullErrors`;
  - the action is `OpenFolder(folder.id)`, labelled `fork_action_open_folder`;
  - the cards keep the order of `folders`, and a folder with no status gives no card.

- [x] Write `FolderFaultsTest` first (`// SPEC:ui-design:R23`):
  - `errorState_oneCardWithText`: "Can't sync: folder path missing";
  - `pullErrors_plural`: "3 files couldn't sync", and "1 file couldn't sync" for one;
  - `errorAndPullErrors_oneCardErrorFirst`;
  - `blankLabel_titleIsId`;
  - `healthyFolder_noCard`;
  - `noStatus_noCard`.
- [x] Run it. Expected: compilation fails.
- [x] Implement; add the Task 9 strings. Run the test and the resource check. Expected: pass.
- [x] Commit: `feat(status): folder fault cards (r23)`.

### Task 10: The Status screen

**Files:**
- create `status/StatusFragment.kt` (class `ForkStatusFragment`, a `ComposeView` host as in `DrawerFragment.kt`), `status/StatusScreen.kt` (composable) and `status/StatusDetails.kt` (details model);
- change `activities/MainActivity.java` (hook: create and restore `ForkStatusFragment` instead of `StatusFragment`; the tab title is unchanged);
- strings (Task 10 rows);
- test `status/StatusDetailsTest.kt`.

**Depends on:** Tasks 6, 7, 9
**Provides:**
- `data class DetailRow(val label: String, val value: String)`;
- `object StatusDetails { fun rows(res: Resources, uptimeSeconds: Long, memoryBytes: Long, inBytesPerSecond: Long, inTotal: Long, outBytesPerSecond: Long, outTotal: Long, announceConnected: Int, announceTotal: Int): List<DetailRow> }`, with the labels from the String table:
  - uptime as `"%dd %02dh %02dm"`;
  - memory as `Util.readableFileSize`;
  - each rate as today's "`<rate>/s (<total>)`", with rates under 1024 B/s shown as "0 B/s";
  - announce servers as `fork_status_announce_value`.
- The `ForkStatusFragment` screen shows, top to bottom, under `ApplicationTheme(allowWallpaper = false)`:
  1. `RunStateCard(RunStateCards.of(...), full = true)`, collected from `LiveRunState.snapshot`;
  2. the backup card, then the folder cards, each as an `OutlinedCard` with an `ErrorOutline` icon, the title, the text and a text button;
  3. a "Details" heading and the detail rows, shown only while the service is ACTIVE.
- Button results:
  - **`StateAction`:** `StateButtons.perform`; OPEN_STATUS does nothing here.
  - **"Restart app":** the same restart that the drawer's restart entry uses today (find it in `DrawerFragment`/`MainActivity`).
  - **`BackupFix`:**
    - `openFixScreen(context, activity, fix)` when `fix.opensAnotherScreen()`;
    - otherwise it opens `SettingsActivity` with `EXTRA_START_DESTINATION = "ImportExport"`.
  - **`OpenFolder`:** opens `FolderActivity` with `EXTRA_FOLDER_ID`.
- Polling: every `Constants.REST_UPDATE_INTERVAL` while the fragment is resumed and the service is ACTIVE.
  - It calls `restApi.getSystemStatus`, `getTotalConnectionStatistic` and `getFolders`, plus `getFolderStatus` per folder, as today's `StatusFragment` does.
  - It re-reads the backup prefs on each poll.
  - It gets the service through `MainActivity`'s binding, as `DrawerFragment` does.

- [x] Write `StatusDetailsTest` first (`// SPEC:ui-design:R23`):
  - `rows_labelsAndOrder`: Uptime, Memory, Download, Upload, Announce servers;
  - `uptime_format`: 93 784 s gives "1d 02h 03m";
  - `rate_underOneKiB_isZero`;
  - `announce_twoOfThree`: "2 of 3 connected".
- [x] Run it. Expected: compilation fails.
- [x] Implement the model, the screen, the fragment and the MainActivity hook; add the strings. Run the test, `:app:compileDebugKotlin` and `:app:lintDebug`. Expected: pass; lint 0 errors.
- [x] Commit: `feat(status): run-state card, fault cards and details on status (r23, r34)`.

### Task 11: The Run conditions screens

**Files:**
- change `service/RunConditionEvaluator.java` (fork-only): add `decideObject`;
- change `settings/SettingsRunConditionsScreen.kt` (hook: the one-line card as the first item);
- change `activities/SyncConditionsActivity.java` (hooks: the title, saving on change, the card in a `ComposeView`);
- change `res/layout/activity_sync_conditions.xml` (move the metered Wi-Fi switch above the selected-networks one; add a `ComposeView` with `@+id/forkRunStateCard` under the header);
- strings (Task 11 row);
- test `service/RunConditionEvaluatorObjectTest.kt` and `status/ObjectTitleTest.kt`.

**Depends on:** Tasks 2, 6
**Provides:**
- `public static Decision decideObject(SharedPreferences prefs, DeviceConditions device, String objectPrefixAndId)`:
  - it gathers the reasons of the checks `checkObjectConditions` makes, in the same order;
  - its `shouldRun` equals `checkObjectConditions(...)` for every input;
  - it sets `onMobileData` and `onEthernet` the way `decide` does.
- `object ObjectTitle { fun of(res: Resources, readableName: String?, objectPrefixAndId: String): String }`: `fork_run_conditions_for` with the name, or with the id after removing `PREF_OBJECT_PREFIX_FOLDER` or `PREF_OBJECT_PREFIX_DEVICE` when the name is blank.
- **App-wide screen:** the card is `RunStateCard(RunStateCards.of(res, snapshot), full = false)`, collected from `LiveRunState.snapshot`.
- **Per-object screen:**
  - `setTitle(ObjectTitle.of(...))`;
  - each switch and spinner writes its preference when it changes, keeping the existing `onPause` save;
  - the card is `RunStateCards.forObject(res, snapshot, decideObject(prefs, readDeviceConditions, prefixAndId))`, recomputed on each change and on each snapshot.
  - Reading device conditions: if `RunConditionMonitor`'s `readDeviceConditions()` is not reachable, make it package-visible or add a `static DeviceConditions read(Context)` in the monitor; say which in the report.

- [x] Write the tests first:
  - `RunConditionEvaluatorObjectTest`:
    - `decideObject_agreesWithCheckObjectConditions`: table-driven over the existing `checkObjectConditions` test cases, copied from `RunConditionEvaluatorTest`;
    - `decideObject_mobileNotAllowed_onMobile_reasonMobileDataDisallowed` (`// SPEC:ui-design:R43`), with `onMobileData` true;
    - `decideObject_notCharging_reasonNotCharging`.
  - `ObjectTitleTest` (`// SPEC:ui-design:R16`):
    - `named_runConditionsPhotos`: "Run conditions: Photos";
    - `blankName_usesIdWithoutPrefix`.
  - Layout order (`// SPEC:ui-design:R16`): in `ObjectTitleTest`, inflate `activity_sync_conditions.xml` with Robolectric and assert that the metered Wi-Fi switch comes before the selected-networks switch in its parent.
- [x] Run them. Expected: compilation fails (`decideObject` and `ObjectTitle` are missing).
- [x] Implement the evaluator method, the title, the layout change, the per-object hooks and the app-wide card. Run the tests, `RunConditionEvaluatorTest`, `:app:compileDebugKotlin` and `:app:lintDebug`. Expected: pass.
- [x] Commit: `feat(runconditions): live state card, per-object title and order (r16, r43)`.

### Task 12: Device run

**Files:** none; results go in this plan's progress log
**Depends on:** Tasks 1 to 11, pushed as a PR so CI builds the signed debug APK
**Provides:** the device acceptance of R06, R16, R23, R24, R25, R34 and R43

- [x] Push `feat/status-surfaces` and open the PR against `haziaferi/syncthing-fork-fork` (owner's go-ahead first), then download the signed debug APK from CI.
- [x] Install it beside the release app on the LE2123 and the A6013, never over the release app. The owner does the onboarding.
- [x] Check, in light and dark, Italian on one phone and English on the other:
  - **Status:** the card, word, long reasons and button in each reachable state: running, paused by a rule (turn Wi-Fi off with mobile data not allowed), Pause, then Follow rules, then Run anyway. Also the details rows.
  - **Backup card:** set the backup folder to an unwritable path, force the job (`cmd jobscheduler run -f <pkg> 1001`), check the card and its action, then restore the path.
  - **Folder card:** create a folder on a path that does not exist, check the card and "Open folder", then remove the folder.
  - **Notification:** the title, text and actions in each state; a tap on its button changes the state; on the locked screen, the word only.
  - **Tile:** add it, then check its label and subtitle in each state, that a tap does the button's action, and that it updates while the panel is open; exit the app and see "Not running".
  - **Run conditions:** on mobile data with Syncthing running, turn "Run on mobile data" off; the card reads "Paused by your rules · On mobile data" within 12 s. Open a folder's run conditions: the title "Run conditions: <name>" and the order Wi-Fi, metered, selected networks.
  - **7-day notification:** in the debug app, set `auto_backup_last_success` to 8 days ago and note a change with `run-as` (or a debug-only test hook if `run-as` cannot write prefs); the notification appears; after a forced good backup it goes away.
- [x] Measure the contrast of the card, fault card and notification texts on screenshots (R36): 7:1 for text under 24 sp, 3:1 for icons.
- [x] Restore the phones' dark mode, contrast and display settings; uninstall the debug app and remove the test files when the owner is done; log the results.

## Proof for the whole plan

- `:app:testDebugUnitTest :app:lintDebug` passes: 0 failures, the 10 host-only skips, lint 0 errors.
- `python .github/scripts/fork_resource_check.py --base origin/main` exits 0.
- speccheck on `ui-design` and `auto-config-backup` shows 0 BLOCK and 0 REPORT.
- `git diff origin/main --stat -- app/src/main/res/values*/strings.xml app/src/main/res/values*/themes.xml` prints nothing (R41).
- The upstream files changed are only those named in the tasks: `git diff origin/main --stat` lists no other upstream path.

## Progress
Baseline at efc576a5 (worktree build-logs/wt-status, branch feat/status-surfaces): :app:testDebugUnitTest :app:lintDebug → 358 tests, 0 failures, 10 skipped; lint 0 errors. Mode: subagent, tasks run one at a time (one Gradle build at a time).
Task 1: done — commit 54ebe1a3 — review approved; speccheck ui-design 6 ASK / 8 BLOCK / 0 REPORT, auto-config-backup 1 ASK / 4 BLOCK / 0 REPORT (BLOCKs: unchanged citing files, settled at the end); LF checked.
Task 1: minor, left open (fix in the final pass): R25 rule sentence should say "R20 glance word"; R24/R25 Acceptance lack the tile table, "Not running" and lock-screen clauses; R23 rule sentence omits folder cards.
Task 2: review found High: "Stopped" unreachable (no fault path keeps ERROR). Medium: deferred shutdown revives the snapshot after exit; every re-decision notifies; R43 listener untested. Fix round 1 started (runner included the Mediums: each is a real-world bug on the notification/tile). Runner decision: a fault latch in LiveRunState, cleared by STARTING/ACTIVE.
Task 7: committed b1114570; review started.
Task 7: review approved (Lows left open: no card-level test for RETENTION_FAILED at failure==lastSuccess; values() vs entries). Runner proof run pending (a Task 2 fix build is running).
Task 2: fix round 1 → c8061d34; re-review: findings 2-5 fixed, finding 1 fixed except the port fault from INIT. Fix round 2 started. Runner decision: a force choice after a fault wins over the latch (R25 acceptance); Follow rules shows Stopped again while it holds.
Task 7: done — commit b1114570 — runner proof (with Task 2 at c8061d34): BackupFaultTest 6/6, ForkStringsItalianTest 5/5, LiveRunStateTest 14, RunConditionMonitorPrefsTest 5, RunConditionMonitorTest 12, RunConditionEvaluatorTest 49, runstate suites pass; resource check exit 0.
Task 2: done — commits 275399fa..8ef37f14 (fix rounds 1-2) — runner proof: LiveRunStateTest 16, RunConditionMonitorPrefsTest 5, runstate suites pass. Extras kept: onServiceState in onCreate, fault latch with onFault() hooks, mDestroyed guard, decision dedupe, getLastDecision(). Low left open: the deferred-shutdown RestApi could report into a new service within ~1 s.
Task 3: done — commit 5fbe2835 — review approved (Lows only, no fix needed); implementer: NotificationContentTest 13/13, ForkStringsItalianTest 5/5, resource check 0; runner proof folded into the next build.
Task 6: done — commit 46fe08e1 — review approved; implementer: RunStateCardTest 8/8, compileDebugKotlin OK; runner proof folded into the next build. Runner accepted: MONITOR_NOT_LOADED → ErrorOutline/error, a reason with another action (Turn on location) → Info/warning (R06 needs-attention, R21).
Task 6: minor, left open for the final pass: pin the override look in tests; forObject SYNCING test; line 67 over 120 chars; forced states with a null decision show no "You chose …" reason; TalkBack reads the word twice.
Task 4: done — commit 4a252cc0 — review approved; implementer: StateActionReceiverTest 2/2, PersistentNotificationTest 1/1, compileDebugKotlin OK; runner proof folded into the next build. SyncthingService listener hook accepted (in Provides). Existing installs keep their channels' old lock-screen visibility (more private; accepted).
Task 4: minor, left open for the final pass: L1 PendingIntent request code per action; L2 EXTRA_OPEN_STATUS after process death/Recents; L3 tests for OPEN_STATUS, STARTING and channel visibility; L4 optional mDestroyed guard on the redraw.
Task 5: committed 04feef77; review approved with Medium (tile rebinds on every snapshot change) and Low (not-running icon); fix round 1 started. Component name change accepted for v1 (users re-add the tile; note in PR). Low left open: no tile refresh from process start until first bind; requestListeningState on non-active tiles to be checked on device.
Task 5: done — commits 04feef77..17ca48db — fix round 1 checked by the runner (refresh only on (serviceRunning,state) change; paused icon when not running); implementer: TileModelTest 9/9, compileDebugKotlin, lintDebug 0 errors.
Task 9: committed 703da904; review: Medium — state "error" with no error text and 0 pull errors reads "0 files couldn't sync". Runner decision (words to confirm with the owner): a new string fork_status_folder_error_unknown "Can't sync this folder." / "Impossibile sincronizzare questa cartella." for that case. Fix round 1 queued after Task 8 (one implementer at a time); Lows (null-safe label/error) folded in.
Task 8: committed 10e169d1; review: M1 feature-off leaves the notification (miss vs Cases to watch); M2 the notification flashes on the first change after a quiet week. Runner decision on M2 (to confirm with the owner): due also needs the change to have waited past AutoBackupScheduler.MAX_WAIT_MS, so only a change the job failed to cover raises it. Fix round 1 queued after Task 9's fix (M1, M2, L1 @Synchronized, L2 tests). Low left open: AutoBackupSchedulerTest's String under a Long status key.
Task 9: done — commits 703da904, 880d5122 — fix checked by the runner (new string fork_status_folder_error_unknown; null-safe); implementer: FolderFaultsTest 9/9, ForkStringsItalianTest 5/5.
Task 8: done — commits 10e169d1, 026663d0 — fix checked by the runner (cancel() ends with check; due needs the change older than MAX_WAIT_MS; @Synchronized; L2 test); implementer: BackupOverdueTest 11/11, backup tests 132 pass, resource check 0. Open: spec R17/R34 text to gain the MAX_WAIT_MS condition (final pass); AutoBackupSchedulerTest String artefact.
Task 10: done — commit b14cde07 — review approved (no Critical/High/Medium); implementer: StatusDetailsTest 4/4, ForkStringsItalianTest 5/5, lint 0 errors. Lows queued as a follow-up after Task 11: poll only while the tab is shown (setMenuVisibility, a regression vs today); hide announce row at 0 servers (+ R23 note); no lone Details heading; restart dialog survives rotation (MainActivity.showRestartDialog); optional bottom padding and uptime_underOneDay test. Owner wording note: Italian '1 di 3 connessi'.
Task 11: done — commit 01195989 — review approved (Lows only: stale sRunning in tests; per-object card misses device-only changes; reason tests on metered/whitelist branches; ObjectTitle.INSTANCE from Java; whole-object save per change); implementer: 72 tests pass incl. RunConditionEvaluatorObjectTest 3, ObjectTitleTest 3; compileDebugKotlin + lintDebug pass. Monitor gained public static read(Context).
Task 10: follow-up 1312572d checked by the runner (poll only while shown via setMenuVisibility; announce hidden at 0 with R23 note; no lone Details; restart confirm via rememberSaveable; 88 dp padding); implementer: StatusDetailsTest 6/6, lint 0 errors. Final clean-up started (spec wording, PendingIntent codes, forced reason without decision, override tests, test String artefact).
Branch review: no Critical/High. M1 RestApi posts before onCompletion (stale post, rate-limit risk); M2 Stopped on Status has no reason or action. Runner decisions: M1 swap the order; M2 a Stopped long reason + Restart app, words drafted by the runner for the owner to confirm; L2 remove the tile listener in onDestroy. Q2 (latch survives Exit) left for the owner.
Full run at 6ee1e368: :app:testDebugUnitTest :app:lintDebug → 456 tests, 0 failures, 10 skipped; lint 0 errors, 18 warnings. Branch fix (M1, M2, L2) started.
Branch fix: a158788b (RestApi order, Stopped reason + Restart app, tile listener removed in onDestroy) checked by the runner. Final at a158788b: :app:testDebugUnitTest :app:lintDebug → 457 tests, 0 failures, 10 skipped; lint 0 errors; resource check 0; strings.xml/themes.xml diff empty; upstream files touched are only those the tasks name; speccheck ui-design 8 BLOCK / 6 ASK / 0 REPORT, auto-config-backup 4 BLOCK / 1 ASK / 0 REPORT (every BLOCK checked: citing files unaffected by the changed rows). Task 12 waits for the owner's go-ahead to push and open the PR.
Task 12: pushed feat/status-surfaces; PR https://github.com/haziaferi/syncthing-fork-fork/pull/20 opened at a158788b (owner's go-ahead 2026-12-02). Device run waits for CI's debug APK.
Task 12 (device run, local debug APK because GitHub Actions is down; native lib from the earlier CI debug APK, signed with the SDK debug key): A6013 (API 30, en) and LE2123 (API 34, it).
- Passed: Status card in Running, Paused by you, Follow rules, Paused by your rules (Wi-Fi off), Running anyway; notification title/text/actions in each; tile label/subtitle, tap pauses and follows rules, updates with the panel open; app-wide R43 card changed to "Paused by your rules · Wi-Fi not allowed" in 9-13 s; per-folder screen title "Run conditions: S4 test", order Wi-Fi/metered/selected, card follows within 3 s; backup fault card + "Change folder"; 7-day notification "No backup for 7 days" / "Can't write to the backup folder." / "Change folder", gone after a good backup; light mode 15.56:1 text, 9.22:1 buttons; dark card text 14.94:1, error icon 9.54:1, buttons 10.31:1. Lock screen: the persistent notification is not shown at all (low importance), so no names show.
- Found and fixed (7274ebf7): Status details drawn black on dark (1.13:1) → Surface, now 14.94:1; folder error card had no error text after an error event → error state re-queries the folder status.
7274ebf7: :app:testDebugUnitTest :app:lintDebug → 457 tests, 0 failures, 10 skipped; lint 0 errors; pushed to PR #20.
Task 12: Italian notification and tile words checked; after Exit the tile reads Syncthing / Not running and a tap opens the app. Cleanup done: debug app uninstalled on both phones (tile gone with it), test folders removed, dark mode and font scale as before, adb forwards removed, local jniLibs removed. Still to do: the CI build and checks on PR #20 once GitHub Actions is back.
Owner confirmed all open items (2026-12-02). 021f7b4f: Exit clears Stopped (R20), Italian 'Connessi: %1$d di %2$d'; full run 458 tests, 0 failures, 10 skipped; lint 0 errors; resource check 0; pushed; PR description updated. Remaining: CI on PR #20 after the Actions outage, then the owner's merge.
Pre-merge gap check: late-commit review found High (Restart app after a fault was a no-op: ACTION_RESTART only acted while ACTIVE) and Medium (stale folder error kept the card after recovery); plus Low (cold start showed the fault reason). Fixed in edad1352; 459 tests, 0 failures, 10 skipped; lint 0 errors; pushed. Not device-checked: the restart after a real crash or taken port (cannot be triggered here); port taken right after a restart (INIT) still needs Exit and reopen.
Merged: PR #20 squash-merged as 776b91f2 after every check passed at edad1352 (owner approved 2026-12-02); remote and local branch deleted, worktree removed, main fast-forwarded.
Task 12: done (steps ticked) — the APK was built locally instead of downloaded from CI, as logged above; CI later passed on every commit of PR #20. The plan itself is committed through PR #21.
