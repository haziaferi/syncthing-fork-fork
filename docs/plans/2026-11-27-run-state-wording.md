# Run-state words, reasons and the state button: implementation plan

**Goal:** one tested model says, for any moment, which run state the app is in, the word for it, the reasons in short and long form, and what the state button does. Steps 4 and 5 of the ui-design roadmap (Status, notification, tile, widget) then only display it.
**Approach:**
- A new fork-owned Kotlin package, `com.nutomic.syncthingandroid.runstate`, holds the state, the button and the reason words.
- `RunConditionEvaluator` (fork-only) keeps its reason list as it is, because today's Status text and its tests read it. It gains one flag, so the new layer can tell "on mobile data, not allowed" from "mobile data not allowed, but on Wi-Fi".
- The new layer chooses which reasons to show and their words.
- Nothing on screen changes in this step. The tile, notification, Status and widget switch over in steps 4 and 5 (owner, 2026-11-27).
**Stack:** Kotlin and Java (minSdk 23, compileSdk 37); JUnit 4, Robolectric 4.18.1 (`sdk = 37`), Truth.
**Spec:** `docs/specs/ui-design/SPEC.md` rules R20, R21, R25, R17, R18, R41; `docs/specs/run-conditions/SPEC.md` rule R10.
**Carry out with:** `dev-engineering-suite:plan-runner`; tick each step as it is done.

## Applies to every task

- **Branch and worktree:** `feat/run-state-wording`, cut from `origin/main` at `2e3b87f0`, in the worktree `build-logs/wt-run-state`. The plan file stays in the main checkout, uncommitted.
- **Gradle:** from the worktree root in Git Bash, with `export IS_COPILOT=true ANDROID_HOME="$(cygpath -w "$LOCALAPPDATA/Android/Sdk")"`:
  - run it as `cmd //c "start /belownormal /b /wait gradlew.bat --no-daemon <tasks>" > ../<name>.log 2>&1`;
  - one build at a time, never two in parallel;
  - `IS_COPILOT=true` skips the native Syncthing build, which the worktree cannot do;
  - read results from `app/build/test-results/testDebugUnitTest/*.xml`, not from the console.
- **Commits:** conventional commits in lower case, scope `runstate` (or `docs`), `git commit -s`, ending with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.
- **R41, fork-owned files:**
  - New code goes in `app/src/main/java/com/nutomic/syncthingandroid/runstate/`, and tests in `app/src/test/java/com/nutomic/syncthingandroid/runstate/`.
  - New strings go in `res/values/strings_fork.xml` and `res/values-it/strings_fork.xml` only.
  - `res/values*/strings.xml` and the upstream themes files are not edited.
  - `RunConditionEvaluator.java` and its test are fork-only (`git cat-file -e upstream/main:<path>` fails), so Task 4 may edit them.
- **Wording (R17, R18):** the English strings are exactly the text in this plan's tables. Apostrophes are escaped (`\'`). No ALL CAPS, emoji, "please", "!", arrows, "tap" or "click". "Wi-Fi", never "WiFi". The resource check enforces this in every `values*/strings_fork.xml`, the Italian file included.
- **Tests:**
  - Kotlin, Robolectric, with `@RunWith(RobolectricTestRunner::class)` and `@Config(application = android.app.Application::class, sdk = [37])`.
  - Name tests `<what>_<expected>`.
  - Put `// SPEC:ui-design:Rnn` (or `// SPEC:run-conditions:R10`) on the line above every test that proves a rule.
- **Force state:** the stored force choice is `Constants.PREF_BTNSTATE_FORCE_START_STOP`, with the values `BTNSTATE_NO_FORCE_START_STOP` (0), `BTNSTATE_FORCE_START` (1) and `BTNSTATE_FORCE_STOP` (2). A change takes effect when `RunConditionMonitor.ACTION_UPDATE_SHOULDRUN_DECISION` is sent through `LocalBroadcastManager`, as `QuickSettingsTileForce.onClick` does today.

## Already failing before this plan

No tests were failing. The tree at `2e3b87f0` is identical to `b0fad92e`, where `:app:testDebugUnitTest :app:lintDebug` gave 234 tests, 7 skipped (the symbolic-link tests this host cannot run), 0 failures, and lint 0 errors / 5 warnings (2026-11-26).

## Decisions taken with the owner (2026-11-27)

- **Forced and syncing:** when you chose Run anyway and Syncthing is transferring, the state is Running anyway. Its button stays Follow rules; progress can appear in the notification text in step 4.
- **"Allowed" reasons:** today's lines that say why Syncthing may run (on Wi-Fi, unmetered and so on) get their own R21 rows. While running, the explanation shows those; while paused, the reasons that stop it. Task 1 drafts the rows; the owner approves them by approving this plan.
- **Italian:** the plan drafts an Italian version of every fork string (step 1's five and this step's); the owner reviews it here before the run.
- **Scope:** model only. No surface changes in this step.

## Cases to watch

- **Forced state while the service has not caught up:** you chose Pause and the service is still ACTIVE, or Run anyway and it is still DISABLED. The state follows your choice at once (Paused by you, Running anyway), so the button you just pressed changes to Follow rules (test in Task 2).
- **Fault or start-up beats a force choice:** ERROR is Stopped and INIT or STARTING is Starting, whatever the force choice (test in Task 2).
- **No devices connected:** completion -1 with no force choice is Running, not Syncing (test in Task 2).
- **Mobile data not allowed, on Wi-Fi:** the evaluator still lists `MOBILE_DATA_DISALLOWED`. The shown reasons must not say "On mobile data" (test in Task 5).
- **Flight mode allowed, no network:** the decision lists `NOT_ON_WIFI` before `ON_FLIGHT_MODE`, and it runs. Only Flight mode shows (test in Task 5).
- **Time schedule, last run under a minute ago:** the long form reads "… The last run was less than a minute ago." (test in Task 5).
- **Italian short forms at the limit:** "Wi-Fi senza internet; dati mobili non consentiti" is exactly 48 characters. The length test runs in Italian too (Task 6).
- **A fork key missing in Italian:** a test compares the key sets of both files (Task 6).

## Questions for you

None open. Review Task 1's new R21 rows and Task 6's Italian table: approving the plan approves them.

---

### Task 1: Spec changes, R21's "allowed" rows and run-conditions R10

**Files:** change `docs/specs/ui-design/SPEC.md`, `docs/specs/ui-design/SPEC-history.md`, `docs/specs/run-conditions/SPEC.md`, `docs/specs/run-conditions/SPEC-history.md`
**Depends on:** none
**Provides:** the rule text Tasks 4 to 6 build to

- [x] In ui-design R21, change the **Rule** to:

  > Each reason in the run-decision explanation has a short form for glance surfaces, at most 48 characters, and a long form for Status, in the words below. While Syncthing runs, the explanation shows the reasons that let it run; while it is paused, the reasons that stop it. They replace every `reason_*` string in `strings.xml:893-930`, and finalise run-conditions R10's reason.

- [x] Add these rows to R21's **Values** table, after "flight mode, allowed":

  | Reason | Short | Long |
  |---|---|---|
  | on mobile data, allowed | "On mobile data, which you allowed" | "Running on mobile data, which you allowed." |
  | roaming allowed | "Roaming allowed" | "You allowed mobile data while roaming too." |
  | not roaming | "Not roaming" | "The phone isn't roaming." |
  | on Wi-Fi, allowed | "On Wi-Fi" | "Running on Wi-Fi or Ethernet, which you allowed." |
  | metered Wi-Fi allowed | "Metered Wi-Fi allowed" | "You allowed metered Wi-Fi too." |
  | unmetered Wi-Fi | "Wi-Fi is unmetered" | "This Wi-Fi is unmetered." |
  | allowed Wi-Fi network | "On an allowed Wi-Fi network" | "This Wi-Fi network is allowed." |

- [x] Change R21's **Acceptance** to: "A unit test finds every short form at 48 characters or fewer, in every language the app ships, and the run decision for each case returns its row's words: the reasons that let it run while it runs, the reasons that stop it while it is paused."
- [x] Set R21's **Since** to `2026-11-27 · owner · allowed reasons added`.
- [x] Append to ui-design `SPEC-history.md`: `- 2026-11-27 · R21 · changed · rows for the reasons that let Syncthing run; shown while running · owner`
- [x] In run-conditions R10, change the **Rule** to: "The explanation keeps its existing reasons and adds one for a Wi-Fi without internet that does not count (R07). Its words are ui-design R21's." Set its **Since** to `2026-11-27 · owner · wording from ui-design R21`.
- [x] Append to run-conditions `SPEC-history.md`: `- 2026-11-27 · R10 · changed · wording final, from ui-design R21 · owner`
- [x] Run speccheck on both specs, and rebuild the index where it asks:
  - `SC=$(ls -d ~/.claude/plugins/cache/*/dev-engineering-suite/*/skills/project-spec-writer/scripts/speccheck.py | sort -V | tail -1)`
  - `python "$SC" docs/specs/ui-design/SPEC.md --base origin/main`
  - `python "$SC" docs/specs/run-conditions/SPEC.md --base origin/main`
  - `--write-index` if either reports an out-of-date acceptance list.
  - Expected: 0 BLOCK on both; ASK only for R21 and run-conditions R10, both approved with this plan.
- [x] Commit the four files: `docs(specs): r21 rows for the reasons that let syncthing run, r10 wording final`.

### Task 2: Run state and its word (R20)

**Files:** create `runstate/RunState.kt`; add strings to `res/values/strings_fork.xml`; test `runstate/RunStateTest.kt`
**Depends on:** none
**Provides:**
- `enum class RunState(@StringRes val word: Int, @StringRes val glanceWord: Int)` with `RUNNING, SYNCING, PAUSED_BY_RULES, RUNNING_ANYWAY, PAUSED_BY_YOU, STARTING, STOPPED`;
- `RunState.Companion.of(service: SyncthingService.State, forceButtonState: Int, syncCompletion: Int): RunState`. `syncCompletion` has the meaning `NotificationHandler` gives it: -1 means no device connected, 100 means up to date, 0 to 99 means syncing.

- [x] Write `RunStateTest` first:
  - `of_mapsEveryCase_toItsState` (`// SPEC:ui-design:R20`), table-driven over:

    | service | force | completion | state |
    |---|---|---|---|
    | ERROR | any of the three | 50 | STOPPED |
    | INIT, STARTING | any of the three | 50 | STARTING |
    | ACTIVE | FORCE_START | 50 | RUNNING_ANYWAY |
    | DISABLED | FORCE_START | -1 | RUNNING_ANYWAY |
    | ACTIVE, DISABLED | FORCE_STOP | 50 | PAUSED_BY_YOU |
    | ACTIVE | NO_FORCE | 0, 99 | SYNCING |
    | ACTIVE | NO_FORCE | 100, -1 | RUNNING |
    | DISABLED | NO_FORCE | 50 | PAUSED_BY_RULES |

  - `word_isTheR20Word` (`// SPEC:ui-design:R20`): `getString(state.word)` for each state equals "Running", "Syncing", "Paused by your rules", "Running anyway", "Paused by you", "Starting", "Stopped".
  - `glanceWord_shortensOnlyPausedByRules` (`// SPEC:ui-design:R20`): the glance word is "Paused" for PAUSED_BY_RULES, and the state's own word for every other state.
- [x] Run `:app:testDebugUnitTest --tests com.nutomic.syncthingandroid.runstate.RunStateTest`. Expected: compilation fails with `Unresolved reference 'RunState'`.
- [x] Add the strings to `res/values/strings_fork.xml`:

  | Key | English |
  |---|---|
  | `fork_state_running` | Running |
  | `fork_state_syncing` | Syncing |
  | `fork_state_paused_by_rules` | Paused by your rules |
  | `fork_state_paused_glance` | Paused |
  | `fork_state_running_anyway` | Running anyway |
  | `fork_state_paused_by_you` | Paused by you |
  | `fork_state_starting` | Starting |
  | `fork_state_stopped` | Stopped |

- [x] Write `RunState.kt`: the enum with its word resources, and `of(...)` following the table. The force choice decides the forced states before completion is read; ERROR, INIT and STARTING come first.
- [x] Run the same command. Expected: `RunStateTest` 3 tests, 0 failures.
- [x] Commit: `feat(runstate): run states and their words (r20)`.

### Task 3: The state button (R25)

**Files:** create `runstate/StateButton.kt`; add strings to `res/values/strings_fork.xml`; test `runstate/StateButtonTest.kt`
**Depends on:** Task 2 (`RunState`, and the same strings file)
**Provides:**
- `enum class StateAction(@StringRes val label: Int, val forceStateAfter: Int?)` with `PAUSE` (FORCE_STOP), `RUN_ANYWAY` (FORCE_START), `FOLLOW_RULES` (NO_FORCE_START_STOP), `OPEN_STATUS` (null);
- `val RunState.button: StateAction?`;
- `object StateButtons { fun perform(action: StateAction, prefs: SharedPreferences, send: (Intent) -> Unit) }`. It writes `forceStateAfter` to `PREF_BTNSTATE_FORCE_START_STOP` with `commit()` and sends one `Intent(RunConditionMonitor.ACTION_UPDATE_SHOULDRUN_DECISION)`. For `OPEN_STATUS` it writes and sends nothing: opening Status is the surface's job, in step 4.
- `fun StateButtons.perform(action: StateAction, context: Context)`, which calls the above with the default shared preferences and `LocalBroadcastManager.getInstance(context)::sendBroadcast`.

- [x] Write `StateButtonTest` first:
  - `button_followsTheR25Table` (`// SPEC:ui-design:R25`):
    - RUNNING and SYNCING give PAUSE;
    - PAUSED_BY_RULES gives RUN_ANYWAY;
    - RUNNING_ANYWAY and PAUSED_BY_YOU give FOLLOW_RULES;
    - STARTING gives null;
    - STOPPED gives OPEN_STATUS.
  - `label_isTheR25Word` (`// SPEC:ui-design:R25`): the labels read "Pause", "Run anyway", "Follow rules", "Open".
  - `oneTap_reachesTheResult_andFollowRulesReturnsControl` (`// SPEC:ui-design:R25`). For each starting state with a button other than OPEN_STATUS:
    - call `perform` with a recording `send`;
    - read back `RunState.of(<the service state the start implies>, prefs force, 100)`;
    - check the result is the table's (Pause gives PAUSED_BY_YOU, Run anyway gives RUNNING_ANYWAY, Follow rules leaves force NO_FORCE_START_STOP);
    - check exactly one intent with action `ACTION_UPDATE_SHOULDRUN_DECISION` was sent;
    - then, from PAUSED_BY_YOU and from RUNNING_ANYWAY, `perform(FOLLOW_RULES)` stores NO_FORCE_START_STOP.
  - `openStatus_changesNothing`: prefs untouched, nothing sent.
- [x] Run `:app:testDebugUnitTest --tests com.nutomic.syncthingandroid.runstate.StateButtonTest`. Expected: compilation fails with `Unresolved reference 'StateAction'`.
- [x] Add the strings:

  | Key | English |
  |---|---|
  | `fork_action_pause` | Pause |
  | `fork_action_run_anyway` | Run anyway |
  | `fork_action_follow_rules` | Follow rules |
  | `fork_action_open` | Open |

- [x] Write `StateButton.kt`.
- [x] Run the same command. Expected: 4 tests, 0 failures.
- [x] Commit: `feat(runstate): the state button and its action (r25)`.

### Task 4: The decision knows whether it is on mobile data

**Files:** change `service/RunConditionEvaluator.java`; test in `service/RunConditionEvaluatorTest.java`
**Depends on:** none
**Provides:**
- `Decision.onMobileData` (`public final boolean`): true when `device.transport == Transport.MOBILE` at the time of the decision, on every return path of `decide()`. Add a constructor `Decision(boolean shouldRun, List<Reason> reasons, boolean timeConditionMatch, int minutesSinceLastRun, boolean onMobileData)`, and keep the four-argument one, passing `false`.
- `Reason.MONITOR_NOT_LOADED(R.string.reason_run_condition_monitor_not_instantiated, false)`, added last in the enum. `decide()` never returns it; Status adds it in step 4 when the monitor is missing, as `SyncthingService` does today with that string.

- [x] Write the tests first, in `RunConditionEvaluatorTest` (Java, beside the existing ones, with their `device()` and `wifi()` helpers):
  - `onMobileData_trueOnlyOnMobileTransport`: `decide(device().transport(Transport.MOBILE).build()).onMobileData` is true; `decide(wifi()).onMobileData` is false; `decide(device().build()).onMobileData` (no network) is false.
  - `onMobileData_setOnEarlyReturns`: with `PREF_BTNSTATE_FORCE_START_STOP` = FORCE_STOP and transport MOBILE, `onMobileData` is true.
- [x] Run `:app:testDebugUnitTest --tests com.nutomic.syncthingandroid.service.RunConditionEvaluatorTest`. Expected: compilation fails with `cannot find symbol ... onMobileData`.
- [x] Add the field, the constructor and the enum constant, and pass the flag on every `return new Decision(...)` in `decide()`.
- [x] Run the same command. Expected: every `RunConditionEvaluatorTest` test passes, the existing ones unchanged. Then run `--tests com.nutomic.syncthingandroid.service.RunConditionExplanationTest` and `--tests com.nutomic.syncthingandroid.service.RunConditionMonitorTest`. Expected: all pass, since today's explanation does not change.
- [x] Commit: `feat(runconditions): decision records mobile data, reason for an unloaded monitor`.

### Task 5: Reason words and which reasons show (R21)

**Files:** create `runstate/RunReasons.kt`; add strings and plurals to `res/values/strings_fork.xml`; test `runstate/RunReasonsTest.kt`
**Depends on:** Tasks 1, 3 (same strings file) and 4 (`onMobileData`, `MONITOR_NOT_LOADED`)
**Provides:**
- `data class ReasonWords(@StringRes val short: Int, @StringRes val long: Int, val letsItRun: Boolean, @StringRes val action: Int? = null)`;
- `object RunReasons`, with:
  - `fun words(reason: Reason): ReasonWords`, total over the enum;
  - `fun shown(decision: Decision): List<Reason>`, keeping the decision's order. When `shouldRun`, it keeps the reasons whose `letsItRun` is true; otherwise the others. It drops `MOBILE_DATA_DISALLOWED` unless `decision.onMobileData`.
  - `fun shortText(res: Resources, reason: Reason): String` and `fun longText(res: Resources, reason: Reason, decision: Decision): String`. The long form of `NOT_WITHIN_TIME_FRAME` puts in the duration: `fork_duration_under_a_minute` when `minutesSinceLastRun` is 0, otherwise `fork_duration_minutes`, a plural with `%d`.

- [x] Write `RunReasonsTest` first:
  - `words_matchR21` (`// SPEC:ui-design:R21`): table-driven over the rows below, checking the exact English short and long text and `letsItRun`. The time-schedule long form is checked through `longText` with `minutesSinceLastRun` 5: "You run Syncthing on a schedule. The last run was 5 minutes ago."
  - `shortForms_atMost48Characters` (`// SPEC:ui-design:R21`): every `Reason`'s short text has length 48 or less.
  - `shown_whileRunningOnWifi_isTheAllowedReasons` (`// SPEC:ui-design:R21`): with default prefs and `wifi()` (copy the helpers from `RunConditionEvaluatorTest`), `shown(decide(...))` is `[ON_WIFI, ON_NONMETERED_WIFI, ON_WHITELISTED_WIFI]`; `MOBILE_DATA_DISALLOWED` is absent.
  - `shown_onMobileDataNotAllowed_saysOnMobileData`: `PREF_RUN_ON_WIFI` false, transport MOBILE. Shown is `[MOBILE_DATA_DISALLOWED, WIFI_DISALLOWED]`, whose short texts are "On mobile data" and "Wi-Fi not allowed".
  - `shown_flightModeAllowed_isFlightModeOnly`: `PREF_RUN_IN_FLIGHT_MODE` true, no network. It runs, and shown is `[ON_FLIGHT_MODE]`.
  - `shown_forcedStop_isYouChosePause`: FORCE_STOP gives `[FORCE_STOP]`, short "You chose Pause".
  - `shown_wifiWithoutInternet_isTheR07Reason` (`// SPEC:run-conditions:R10`): Wi-Fi connected and not validated, mobile data not allowed, mobile connected. Shown contains `WIFI_WITHOUT_INTERNET`, short "Wi-Fi has no internet; mobile data not allowed".
  - `longText_timeScheduleUnderAMinute`: `minutesSinceLastRun` 0 gives "You run Syncthing on a schedule. The last run was less than a minute ago."
  - `actions_onlyForLocationAndMonitor`: `LOCATION_UNAVAILABLE` has action "Turn on location", `MONITOR_NOT_LOADED` has "Restart app", every other reason has none.
- [x] Run `:app:testDebugUnitTest --tests com.nutomic.syncthingandroid.runstate.RunReasonsTest`. Expected: compilation fails with `Unresolved reference 'RunReasons'`.
- [x] Add the strings, keyed `fork_reason_<name>_short` and `fork_reason_<name>_long`, where `<name>` is the enum name in lower case (for example `fork_reason_not_on_wifi_short`):

  | Reason | Lets it run | Short | Long |
  |---|---|---|---|
  | FORCE_START | yes | You chose Run anyway | Running because you chose Run anyway. Your rules apply again when you choose Follow rules. |
  | FORCE_STOP | no | You chose Pause | Paused because you chose Pause. Your rules apply again when you choose Follow rules. |
  | NOT_WITHIN_TIME_FRAME | no | Waiting for the next scheduled run | You run Syncthing on a schedule. The last run was %s ago. |
  | NOT_CHARGING | no | Not charging | You run Syncthing only while the phone is charging. |
  | NOT_ON_BATTERY_POWER | no | Charging | You run Syncthing only on battery power. |
  | NOT_WHILE_POWER_SAVING | no | Battery saver is on | You pause Syncthing while battery saver is on. |
  | NOT_WHILE_AUTO_SYNC_DATA_DISABLED | no | Android auto-sync is off | You follow Android's auto-sync setting, and it is off. |
  | MOBILE_DATA_DISALLOWED | no | On mobile data | Mobile data is connected, and you haven't allowed it. |
  | ON_MOBILE_DATA | yes | On mobile data, which you allowed | Running on mobile data, which you allowed. |
  | NOT_ON_MOBILE_DATA | no | No mobile data | You allowed mobile data, but none is connected. |
  | ON_ROAMING_NONROAMING_MOBILE_DATA | yes | Roaming allowed | You allowed mobile data while roaming too. |
  | ON_NONROAMING_MOBILE_DATA | yes | Not roaming | The phone isn't roaming. |
  | NOT_NONROAMING_MOBILE_DATA | no | Roaming | The phone is roaming, and you allowed mobile data only when not roaming. |
  | WIFI_DISALLOWED | no | Wi-Fi not allowed | You haven't allowed Wi-Fi or Ethernet. |
  | ON_WIFI | yes | On Wi-Fi | Running on Wi-Fi or Ethernet, which you allowed. |
  | NOT_ON_WIFI | no | No Wi-Fi | You allowed Wi-Fi, but none is connected. |
  | WIFI_WITHOUT_INTERNET | no | Wi-Fi has no internet; mobile data not allowed | This Wi-Fi has no internet, and you haven't allowed mobile data, which Android would use instead. |
  | ON_METERED_NONMETERED_WIFI | yes | Metered Wi-Fi allowed | You allowed metered Wi-Fi too. |
  | ON_NONMETERED_WIFI | yes | Wi-Fi is unmetered | This Wi-Fi is unmetered. |
  | NOT_NONMETERED_WIFI | no | Wi-Fi is metered | This Wi-Fi is metered, and you allowed unmetered Wi-Fi only. |
  | ON_WHITELISTED_WIFI | yes | On an allowed Wi-Fi network | This Wi-Fi network is allowed. |
  | NOT_ON_WHITELISTED_WIFI | no | Not one of your Wi-Fi networks | This Wi-Fi isn't one of your selected Wi-Fi networks. |
  | LOCATION_UNAVAILABLE | no | Can't read the Wi-Fi name | You run Syncthing on selected Wi-Fi networks only, and Android hides the Wi-Fi name while location is off. |
  | ON_FLIGHT_MODE | yes | Flight mode | Running in flight mode, which you allowed. |
  | MONITOR_NOT_LOADED | no | Run conditions not loaded | Run conditions didn't load. Restart the app; if this comes back, report it. |

  Plus:
  - `fork_duration_under_a_minute` "less than a minute";
  - plurals `fork_duration_minutes`, one "%d minute", other "%d minutes";
  - `fork_action_turn_on_location` "Turn on location";
  - `fork_action_restart_app` "Restart app".
- [x] Write `RunReasons.kt`.
- [x] Run the same command. Expected: 9 tests, 0 failures.
- [x] Commit: `feat(runstate): reason words and which reasons show (r21)`.

### Task 6: Italian for every fork string

**Files:** create `res/values-it/strings_fork.xml`; test `runstate/ForkStringsItalianTest.kt`
**Depends on:** Tasks 2, 3 and 5 (all English keys exist)
**Provides:** an Italian value for every key and plural in `values/strings_fork.xml`

- [x] Write `ForkStringsItalianTest` first:
  - `italian_hasEveryForkKey` (`// SPEC:ui-design:R41`): parse `src/main/res/values/strings_fork.xml` and `src/main/res/values-it/strings_fork.xml` with `javax.xml.parsers.DocumentBuilderFactory` (paths relative to the `app` module, the unit tests' working directory). The sets of `string` and `plurals` names are equal.
  - `italianShortForms_atMost48Characters` (`// SPEC:ui-design:R21`), with `@Config(qualifiers = "it")`: `RunReasons.shortText` for every `Reason` has length 48 or less.
  - `italianWords_areTheReviewedText`, with `@Config(qualifiers = "it")`: `getString(RunState.PAUSED_BY_RULES.word)` is "In pausa per le tue regole", and `StateAction.RUN_ANYWAY.label` is "Esegui comunque".
- [x] Run `:app:testDebugUnitTest --tests com.nutomic.syncthingandroid.runstate.ForkStringsItalianTest`. Expected: `italian_hasEveryForkKey` fails, because the Italian file does not exist.
- [x] Write `res/values-it/strings_fork.xml` with the text below, apostrophes escaped:

  | Key | Italian |
  |---|---|
  | fork_ui_density_title | Densità |
  | fork_ui_density_standard | Standard |
  | fork_ui_density_compact | Compatta |
  | fork_ui_wallpaper_colours_title | Usa i colori dello sfondo |
  | fork_ui_wallpaper_colours_summary | Colori dal tuo sfondo, con più contrasto |
  | fork_state_running | In esecuzione |
  | fork_state_syncing | In sincronizzazione |
  | fork_state_paused_by_rules | In pausa per le tue regole |
  | fork_state_paused_glance | In pausa |
  | fork_state_running_anyway | In esecuzione comunque |
  | fork_state_paused_by_you | Messo in pausa da te |
  | fork_state_starting | Avvio in corso |
  | fork_state_stopped | Arrestato |
  | fork_action_pause | Metti in pausa |
  | fork_action_run_anyway | Esegui comunque |
  | fork_action_follow_rules | Segui le regole |
  | fork_action_open | Apri |
  | fork_action_turn_on_location | Attiva la posizione |
  | fork_action_restart_app | Riavvia l'app |
  | fork_duration_under_a_minute | meno di un minuto |
  | fork_duration_minutes | one "%d minuto", other "%d minuti" |

  | Reason | Short | Long |
  |---|---|---|
  | FORCE_START | Hai scelto Esegui comunque | In esecuzione perché hai scelto Esegui comunque. Le tue regole tornano a valere quando scegli Segui le regole. |
  | FORCE_STOP | Hai scelto Metti in pausa | In pausa perché hai scelto Metti in pausa. Le tue regole tornano a valere quando scegli Segui le regole. |
  | NOT_WITHIN_TIME_FRAME | In attesa della prossima esecuzione programmata | Esegui Syncthing secondo una pianificazione. L'ultima esecuzione è stata %s fa. |
  | NOT_CHARGING | Non in carica | Esegui Syncthing solo mentre il telefono è in carica. |
  | NOT_ON_BATTERY_POWER | In carica | Esegui Syncthing solo quando il telefono va a batteria. |
  | NOT_WHILE_POWER_SAVING | Risparmio energetico attivo | Metti in pausa Syncthing mentre il risparmio energetico è attivo. |
  | NOT_WHILE_AUTO_SYNC_DATA_DISABLED | Sincronizzazione automatica disattivata | Segui l'impostazione di sincronizzazione automatica di Android, ed è disattivata. |
  | MOBILE_DATA_DISALLOWED | Su dati mobili | I dati mobili sono connessi, e non li hai consentiti. |
  | ON_MOBILE_DATA | Su dati mobili, che hai consentito | In esecuzione con i dati mobili, che hai consentito. |
  | NOT_ON_MOBILE_DATA | Nessun dato mobile | Hai consentito i dati mobili, ma non sono connessi. |
  | ON_ROAMING_NONROAMING_MOBILE_DATA | Roaming consentito | Hai consentito i dati mobili anche in roaming. |
  | ON_NONROAMING_MOBILE_DATA | Non in roaming | Il telefono non è in roaming. |
  | NOT_NONROAMING_MOBILE_DATA | In roaming | Il telefono è in roaming, e hai consentito i dati mobili solo fuori dal roaming. |
  | WIFI_DISALLOWED | Wi-Fi non consentito | Non hai consentito Wi-Fi o Ethernet. |
  | ON_WIFI | Su Wi-Fi | In esecuzione su Wi-Fi o Ethernet, che hai consentito. |
  | NOT_ON_WIFI | Nessun Wi-Fi | Hai consentito il Wi-Fi, ma nessuno è connesso. |
  | WIFI_WITHOUT_INTERNET | Wi-Fi senza internet; dati mobili non consentiti | Questo Wi-Fi non ha internet, e non hai consentito i dati mobili, che Android userebbe al suo posto. |
  | ON_METERED_NONMETERED_WIFI | Wi-Fi a consumo consentito | Hai consentito anche il Wi-Fi a consumo. |
  | ON_NONMETERED_WIFI | Wi-Fi non a consumo | Questo Wi-Fi non è a consumo. |
  | NOT_NONMETERED_WIFI | Wi-Fi a consumo | Questo Wi-Fi è a consumo, e hai consentito solo Wi-Fi non a consumo. |
  | ON_WHITELISTED_WIFI | Su una rete Wi-Fi consentita | Questa rete Wi-Fi è consentita. |
  | NOT_ON_WHITELISTED_WIFI | Non è una delle tue reti Wi-Fi | Questo Wi-Fi non è tra le reti Wi-Fi che hai selezionato. |
  | LOCATION_UNAVAILABLE | Nome del Wi-Fi non leggibile | Esegui Syncthing solo sulle reti Wi-Fi selezionate, e Android nasconde il nome del Wi-Fi mentre la posizione è disattivata. |
  | ON_FLIGHT_MODE | Modalità aereo | In esecuzione in modalità aereo, che hai consentito. |
  | MONITOR_NOT_LOADED | Condizioni di esecuzione non caricate | Le condizioni di esecuzione non si sono caricate. Riavvia l'app; se succede di nuovo, segnalalo. |

- [x] Run the same command. Expected: 3 tests, 0 failures. Then `python .github/scripts/fork_resource_check.py --base origin/main`. Expected: exit 0, with the Italian file checked.
- [x] Commit: `feat(runstate): italian for the fork's strings`.

## Proof for the whole plan

- `:app:testDebugUnitTest :app:lintDebug` passes:
  - 234 tests before this plan, plus Task 2's 3, Task 3's 4, Task 4's 2, Task 5's 9 and Task 6's 3: 255 tests, 7 skipped, 0 failures;
  - lint 0 errors / 5 warnings, as on `main`.
- `python .github/scripts/fork_resource_check.py --base origin/main` exits 0.
- speccheck on both specs against `origin/main`: 0 BLOCK, ASK only for the rules this plan changes.
- `git diff origin/main --stat -- app/src/main/res/values*/strings.xml app/src/main/res/values*/themes.xml` prints nothing (R41).
- No device run. Nothing on screen changes in this step; the phones come in with steps 4 and 5.

## Progress

- Run started 2026-11-27, subagent mode (owner), one task at a time for CPU. Worktree build-logs/wt-run-state, branch feat/run-state-wording from 2e3b87f0. Baseline suite not rerun: the tree is identical to b0fad92e (234 tests, 7 skipped, 0 failures; lint 0 errors / 5 warnings, 2026-11-26).
- Task 1: review (runner, docs-only diff) — missing: R21 Rule lacks the plan's sentence on which reasons show (implementer believed main had it; SPEC.md:474 shows it does not). Fix round 1 started. Commit trailer names Claude Sonnet 5.5 (the model that wrote it), not Opus as the plan says: accepted as accurate.
- Task 1: done — commits 2e3b87f0..9af5d1f1 (91bdf338, 9af5d1f1) — speccheck ui-design → 0 BLOCK, 1 ASK (R21, approved), 0 REPORT; run-conditions → 1 BLOCK (RunConditionEvaluatorTest cites R10 and is unchanged until Task 4), 0 ASK. Runner rulings: R10 text names 'the ui-design spec (section 4, Reasons)' instead of a bare R21 token (speccheck reads it as run-conditions R21); network-detection plan line 76 gained a note that R10's wording is final.
- Task 2: review — matches; Extra/Medium: strings_fork.xml committed with CRLF line endings (whole-file rewrite). Fix round 1 started. Low, left open: RunState.values() vs entries in the test; two-step when in RunState.of; @JvmStatic kept for the Java callers to come (tile, notification).
- Task 2: done — commits 9af5d1f1..d9a09ef5 (3533daac, d9a09ef5 LF fix) — implementer's RunStateTest → 3 tests, 0 failures; review approved after fix round 1 (runner checked git ls-files --eol: i/lf, diff additions only). Runner's own proof run folded into Task 3's (RunStateTest + StateButtonTest in one build) to keep CPU load down: other projects' Gradle daemons are running.
- Task 3: done — commit d0867cab — implementer's StateButtonTest + RunStateTest in one build → 7 tests, 0 failures; review approved. Low, left open: LocalBroadcastManager deprecation warning in the build (required by the plan, as in QuickSettingsTileForce; could take @Suppress("DEPRECATION")); one long line in StateButtonTest's loop. Runner's proof run for Tasks 2-4 goes in one build after Task 4.
- Task 4: blocked once — adding Reason.MONITOR_NOT_LOADED fails RunConditionExplanationTest.everyReason_hasTheLegacyLineBreak (not in the task's files). Runner: add its string to that fork-only test's NO_NEWLINE set and raise the count, so the test keeps covering every reason.
- Task 4: review approved (all 10 return paths pass onMobileData; the explanation-test edit keeps every reason covered). Low, left open: onMobileData_setOnEarlyReturns covers FORCE_STOP only (FORCE_START and time-frame returns not asserted); MONITOR_NOT_LOADED Javadoc refers ahead to the run state.
- Task 4: done — commit bed42bda. Runner's proof for Tasks 2-4 (one build): :app:testDebugUnitTest --tests runstate.* --tests service.RunCondition* → BUILD SUCCESSFUL in 2m 48s; RunStateTest 3, StateButtonTest 4, RunConditionEvaluatorTest 44, RunConditionExplanationTest 5, RunConditionMonitorTest 12, 0 failures (result XMLs). Speccheck run-conditions → 0 BLOCK, 0 ASK, 0 REPORT.
- Task 5: done — commit 824bbc19 — implementer's RunReasonsTest → 9 tests, 0 failures; resource check (runner) exit 0; review approved (all 50 strings checked against the plan). Low, left open: a negative minutesSinceLastRun would read '-3 minutes' (coerceAtLeast(0)); Reason.values() vs entries. Runner's proof folded into the final full suite.
- Task 6: done — commit 1e90f911 — implementer's ForkStringsItalianTest failed first (2 of 3), then 3 tests, 0 failures; resource check exit 0; review approved (every Italian string matches the plan; 71 names in both files). Report saved at build-logs/s2-task-6-report.md, not the scratch folder. Low, left open: the key-set test does not compare placeholders (%s, %d); key order differs slightly. Wording suggestions for the owner: 'In carica' to 'Telefono in carica'; 'va a batteria' to 'funziona a batteria'; 'Su dati mobili' to 'Con dati mobili'; 'internet' to 'Internet'; drop the comma before 'e' (calque) in two long forms; auto-sync long form to '..., che è disattivata.'; 'ma nessuno è connesso' to 'ma non sei connesso a nessuna rete'; 'In sincronizzazione' to 'Sincronizzazione in corso'.
- Whole-plan proof (runner): :app:testDebugUnitTest :app:lintDebug → BUILD SUCCESSFUL in 9m 43s; 255 tests, 7 skipped, 0 failures (as the plan expects); lint 0 errors / 7 warnings (plan expects 5): ApplySharedPref and UseKtx at StateButton.kt:41 (prefs.edit()...commit()). Resource check 0; speccheck ui-design 0 BLOCK 1 ASK (R21, approved), run-conditions 0/0/0; upstream strings.xml and themes.xml unchanged. Whole-branch review started.
- Whole-branch review (fresh reviewer): 0 Critical, 0 High. M1 the onMobileData filter had no test that fails without it; M2 Wi-Fi without internet shows 'On mobile data' first (transport is MOBILE then); M3 reasons came from the decision while the word comes from service state and force choice, so they disagree in short windows (stop delay, right after Pause, first frame); M4 'allowed network' shows with no Wi-Fi list, and Wi-Fi lines show on Ethernet. Lows: commit() not needed (apply suffices); OPEN_STATUS silently does nothing; awkward from Java; reasons from a failed branch shown while running; long forms not checked against button labels; Italian length test does not prove the locale. Owner: fix M1-M4 now (shown takes the RunState; Decision records wifiListInUse and onEthernet), write with apply via edit { }, and fix the cheap Lows. End-of-branch fix pass started.
- Fix pass: commits 1e90f911..067c9915 (ca53c794 reasons follow the run state, F1-F4, F8; 32774a71 apply and Java entry points, F5-F7; 067c9915 label tests, F9-F10). Implementer: runstate.* + RunCondition* 93 tests, 0 failures; lint 0 errors / 5 warnings; resource check 0. Scoped re-review and runner's full proof started.
- Fix pass: scoped re-review — F1-F10 all fixed, nothing new; LF in all 7 files. Noted, outside this branch (existing behaviour): with the Wi-Fi list in use, checkWhitelistedWifi reads wifiInfoAvailable, so the evaluator may stop Syncthing on Ethernet (RunConditionEvaluator ~307-326) — follow-up for run-conditions.
- Whole-plan proof after the fix pass (runner): :app:testDebugUnitTest :app:lintDebug → BUILD SUCCESSFUL; 268 tests, 7 skipped, 0 failures (255 planned + 13 from the fix pass; result XMLs written this run); lint 0 errors / 5 warnings (4 ApplySharedPref in auto-backup code, 1 UsableSpace, as main); resource check 0; speccheck ui-design 0 BLOCK 1 ASK (R21, approved) 0 REPORT, run-conditions 0/0/0; upstream strings.xml/themes.xml unchanged; worktree clean. Verification gate (Generation): every task maps to commits and passing tests (T1 91bdf338+9af5d1f1 speccheck; T2 3533daac+d9a09ef5 RunStateTest; T3 d0867cab StateButtonTest; T4 bed42bda evaluator tests; T5 824bbc19 RunReasonsTest; T6 1e90f911 ForkStringsItalianTest; fixes ca53c794 32774a71 067c9915); spec R20 R21 R25 R41 and run-conditions R10 each have tagged tests; no TODO, stub or println in added lines; the new package is not yet used by app code (model only, as planned). Plan complete; branch feat/run-state-wording, 11 commits, not pushed.
- Pre-PR gap pass (owner: fix both): a60d7d13 long schedule gaps read in minutes, hours or days (RunReasonsTest.longText_timeScheduleLongGaps_useHoursAndDays failed first: 60 minutes read '60 minutes'); f20c548a owner-approved Italian wording plus Italian hours and days (ForkStringsItalianTest: italianWords_areTheReviewedText and italianLongGaps_useHoursAndDays failed first). Full suite 270 tests, 7 skipped, 0 failures; lint 0 errors / 5 warnings; resource check 0; Italian placeholders match English (72 keys). Owner chose A for Ethernet with a Wi-Fi list (Ethernet runs): done in its own PR #13. Pushed; PR #14 opened, CI pending.
- Pre-merge (owner: merge if no contradictions and it fits real use): PR #13 (Ethernet runs with the Wi-Fi list on) merged to main as caf75e48. Merged main in (3e5018ac; SPEC-history conflict, both lines kept). Real-world mismatch found and fixed: Decision.onEthernet used the default transport while #13's list rule and isMetered use ethernetConnected, so Ethernet beside an unlisted Wi-Fi that carries traffic would have shown 'This Wi-Fi network is allowed'. 4dd392f4: onEthernet = ethernetConnected (RunConditionEvaluatorTest.onEthernet_followsEthernetConnected and RunReasonsTest.shown_ethernetBesideAnUnlistedWifi_isOnWifiOnly failed first). Full suite 274 tests, 7 skipped, 0 failures; lint 0 errors / 5 warnings; resource check 0; speccheck ui-design 0/1 ASK (R21)/0, run-conditions 0/0/0. Pushed; auto-merge is disabled for the repository, so the squash merge waits for CI.
- Merged: PR #14 squash-merged into main as abe4e7ac after all 7 checks passed on 4dd392f4 (owner: merge it); remote branch deleted; main's tree identical to the PR head.
