# Fresh-eyes audit, 2026-12-25

A review of the whole fork at `6e15de44`: code, screens, specs, rules, CI, upstream distance and public readiness. The verdict on each rule, with proposed wording, is in [fresh-eyes-2026-12-25-rules.md](fresh-eyes-2026-12-25-rules.md).

How it was done: reviewers who had not seen the project read it by area, and a second reviewer tried to refute each finding. The two code and platform passes left 228 findings, some of them reported twice: 9 high, 75 medium, 144 low. A sentence-by-sentence sweep of docs, comments and tests gave 306 more, mostly small; 7 of those were refuted. Baseline before any change: 612 unit tests with 0 failures (10 skipped on Windows), lint 0 errors and 20 warnings, all three specs clean in speccheck.

## Fixed

Each pull request waits for the owner's approval.

| Pull request | What it fixes |
|---|---|
| [PR 48](https://github.com/haziaferi/syncthing-fork-fork/pull/48) | Facts in `CLAUDE.md` and the specs that were no longer true |
| [PR 49](https://github.com/haziaferi/syncthing-fork-fork/pull/49) | GPL-2.0-only code from ownCloud in the share screen, plus a crash and wrong file names there |
| [PR 50](https://github.com/haziaferi/syncthing-fork-fork/pull/50) | Saving in the app reset Syncthing settings the app does not know; versioning cleanup intervals were overwritten; a folder's marker name was lost |
| [PR 51](https://github.com/haziaferi/syncthing-fork-fork/pull/51) | Automatic checks that did not prove what the rules claim; the release variant was never built |
| [PR 52](https://github.com/haziaferi/syncthing-fork-fork/pull/52) | Ignore acted on the wrong request; the camera tile on Android 14 and later; photo and QR scanner on rotation; onboarding's location request |
| [PR 53](https://github.com/haziaferi/syncthing-fork-fork/pull/53) | "Running" shown after Syncthing had stopped; Syncthing left stopped although the rules let it run; exports and restores running beside a starting Syncthing, also after leaving and reopening the app |
| [PR 54](https://github.com/haziaferi/syncthing-fork-fork/pull/54) | A restore after a failed one could delete the configuration and device keys; a failed export destroyed the old file; backups were not read back in full |
| [PR 55](https://github.com/haziaferi/syncthing-fork-fork/pull/55) | The app accepted certificates other than Syncthing's own; phone-to-phone transfer could copy the private key; an unrelated option opened the Web GUI to the network |
| [PR 56](https://github.com/haziaferi/syncthing-fork-fork/pull/56) | "Wi-Fi only" could sync over mobile data behind a VPN; a crash when Android refuses to describe a network; an unread Wi-Fi name kept Syncthing stopped |
| [PR 57](https://github.com/haziaferi/syncthing-fork-fork/pull/57) (draft, for a decision) | At night, the run state in the toolbar was a coloured dot that could hardly be seen on light blue, and some toolbar and status bar icons were white on it; three Settings rows were written with capitals, unlike the rest |
| [PR 58](https://github.com/haziaferi/syncthing-fork-fork/pull/58) | Dialogs that could not be scrolled at large text; back arrows announced as "Main Menu"; the Wi-Fi networks row asking for the wrong thing; a crash on an unknown theme or power source in a restored file |

Three more came out of this audit and have their own descriptions: [PR 60](https://github.com/haziaferi/syncthing-fork-fork/pull/60) (onboarding no longer locks people out, and the Wi-Fi list asks for location all the time; decisions 7 and 8 below), [PR 61](https://github.com/haziaferi/syncthing-fork-fork/pull/61) (storage refused for good) and [PR 62](https://github.com/haziaferi/syncthing-fork-fork/pull/62) (two buttons that did nothing).

On 2026-12-26 each pull request was checked again as it will be after the ones before it are merged. The gaps found were fixed in the pull requests or are named in their descriptions.

### Merge order

All are squash merges. The owner approved these ten, and they were merged on 2026-12-26 in this order: [PR 51](https://github.com/haziaferi/syncthing-fork-fork/pull/51), [PR 48](https://github.com/haziaferi/syncthing-fork-fork/pull/48), [PR 49](https://github.com/haziaferi/syncthing-fork-fork/pull/49), [PR 50](https://github.com/haziaferi/syncthing-fork-fork/pull/50), [PR 52](https://github.com/haziaferi/syncthing-fork-fork/pull/52), [PR 53](https://github.com/haziaferi/syncthing-fork-fork/pull/53), [PR 54](https://github.com/haziaferi/syncthing-fork-fork/pull/54), [PR 55](https://github.com/haziaferi/syncthing-fork-fork/pull/55), [PR 56](https://github.com/haziaferi/syncthing-fork-fork/pull/56) and [PR 58](https://github.com/haziaferi/syncthing-fork-fork/pull/58).

Still open:

1. [PR 60](https://github.com/haziaferi/syncthing-fork-fork/pull/60), then [PR 61](https://github.com/haziaferi/syncthing-fork-fork/pull/61), then [PR 62](https://github.com/haziaferi/syncthing-fork-fork/pull/62): each is built on the one before, and PR 60 on PR 52, PR 56 and PR 58. Merge `main` into each first: keeping an older version of a file there would undo fixes of PR 58.
2. [PR 57](https://github.com/haziaferi/syncthing-fork-fork/pull/57), if wanted, after PR 51 and PR 48. Merge `main` into it, rewrite the resource baseline with `--write-baseline` (only `widget_toolbar.xml` may change, from 4 to 1), and add `primary_dark` to the sentence about `UpstreamColourOverrideTest` in `CLAUDE.md`.

All fixes were also built and tested as one app: every unit test passes and lint has 0 errors. A second review looked for faults that only the combination causes and found none in the app. The combined run first failed five screen tests because of what one test left behind for the next; the test helpers in [PR 55](https://github.com/haziaferi/syncthing-fork-fork/pull/55) and [PR 58](https://github.com/haziaferi/syncthing-fork-fork/pull/58) now clear it.

## Needs a decision

Each line gives the recommendation first, or the decision where the owner has made one. Nothing here was changed.

### Before anyone else installs this fork

1. **Licence.** Say MPL-2.0 everywhere, as the repository already does. GPL-3.0 is possible under MPL-2.0 section 3.3, but then `LICENSE`, the README, the app's licence screen and the file headers must say so. Two methods copied from ownCloud were GPL-2.0-only, which fits neither ([PR 49](https://github.com/haziaferi/syncthing-fork-fork/pull/49) replaces them).
2. **App identity.** Give the fork its own application ID, name, icon and version scheme before the first release. It now shares all four with upstream but cannot share the signing key, so neither app can update or sit beside the other. This is hard to change after a release.
3. **Release path.** Create a private signing key with a backup, and a release workflow. Today the release workflow runs only for upstream's owner, and the only installable builds are debuggable and signed with a published key.
4. **Where people report problems.** Turn on issues and private vulnerability reporting. "Report issue" in the app opens upstream's tracker, the fork's issues are off, and upstream's next sync brings a `SECURITY.md` that sends reports there.
5. **A page about the fork.** Add `FORK.md`: what differs, build status, how to report, AI assistance, licence. The README is upstream's, so every download link leads to another app. The in-app privacy policy is the old official app's, and `privacy-policy.md` does not mention backups or stored Wi-Fi names.
6. **Advisory alerts.** Turn on Dependabot alerts. They open no pull requests. Nothing tells the owner about a vulnerable dependency today.

### Behaviour users see

7. **Refusing a permission locks the user out.** Let people continue without notifications or, on Android 17, local network access. Onboarding keeps "Continue" disabled, the launcher icon always returns there, and after two refusals Android no longer asks (ui-design R44).
8. **The Wi-Fi list needs background location.** When the list is set up in Settings, ask for "Allow all the time" as well. Without it Android hides the Wi-Fi name once the app leaves the screen, and Syncthing pauses on the user's own Wi-Fi while blaming "location is off" (ui-design R21, R44). Found by reading; not run on a phone.
9. **"Up to date" with failed files.** Show "1 folder couldn't sync" on the notification and widget. Both say "Up to date" while a folder has failed files or every folder is paused, because an idle folder always counts as 100% and paused folders are not counted at all (ui-design R24, R26).
10. **Backup password length.** Ask for 12 characters for new passwords, or keep 4 and warn that short ones can be guessed. The archive format uses 1,000 rounds, so one graphics card tries every 4-character password in less than a minute (ui-design R33).
11. **Backup history.** Keep the newest 5 plus the last one of each of the 7 most recent earlier days. Five changes in one day push out every older backup, and automatic pausing by per-folder rules counts as a change (auto-config-backup R11).
12. **Restore ignores "Pause".** Keep the user's Pause or Run anyway choice through a restore. A restore clears it, so Syncthing can start against an explicit stop, for example while the old phone with the same identity still runs.
13. **"Turn Syncthing off on the old phone first"** also appears when the backup is this phone's own. Leave the sentence out there (ui-design R31).
14. **Turning automatic backup off** leaves "Backup failed" on Status for good. Hide it while the feature is off (ui-design R30, R34).
15. **"Up to date" with no backup left.** When the folder holds none of this phone's backups, say so and make a new one (ui-design R29).
16. **Viewing a folder's run conditions can change them.** With an app-wide rule off, opening the folder's screen stores "off" for the folder too. Save only what the user changed.
17. **Charger.** Move the five-second wait off the main thread. The app freezes for 5 seconds at each plug or unplug (run-conditions R11 keeps the code as it is; upstream has cut the wait to half a second).
18. **Mobile networks without internet.** Leave them out of the snapshot. A carrier's call network makes an offline phone read as "on mobile data" (run-conditions R05).
19. **After a shutdown from the Web GUI,** say "Stopped from the Web GUI". Status now says "stopped because of an error", which is not what happened (ui-design R21).
20. **A VPN over both Wi-Fi and mobile data.** Decided on 2026-12-26: it keeps counting as Wi-Fi, so "Wi-Fi only" can use some mobile data (run-conditions R07). The audit had recommended counting it as mobile data.
21. **Restore list without storage access.** Say that access is missing. It says there are no backups (ui-design R31).
22. **Overview of what is built.** Add a build-state table to ui-design. R12, R22 and parts of R11, R13 and R14 describe screens that do not exist yet, in the same present tense as the rest.

### Rules and the app disagree

The app's behaviour looks right in each case but the last, so the suggestion is to update the rule.

- auto-config-backup R17: tapping a "phone is full" failure opens Android's storage settings; the rule says the log.
- auto-config-backup R12: a backup's stamp more than a day ahead of the clock is ignored; the rule says a new backup is never named earlier than the newest one.
- auto-config-backup R22: a restore from the export file also writes `manual_export_last_failure`. The local device ID and the Web GUI password count as changes, and the table does not say whether that is wanted.
- run-conditions R09: "the user's force-stop button" is now Pause.
- ui-design R38: the unit tests and `resources` run on every push to a pull request or to `main`, not on every commit.
- ui-design R41: say whether upstream resources outside `values`, such as layouts, count as upstream files (`activity_sync_conditions.xml` and `file_paths.xml` are already changed), and whether complete Italian is required, as a test demands.
- ui-design R44: the list leaves out the backup screen's "Allow storage access" up to Android 10. Here the app needs a change too: that button gives no reason and does nothing once Android stops asking. Add it to the rule and give it R44's two dialogs.

### Small choices left by the fixes

- auto-config-backup R05 names `ConfigArchive.writeZip`; with [PR 54](https://github.com/haziaferi/syncthing-fork-fork/pull/54) automatic backups are written by `ConfigArchive.writeZipDirect`, with the same encryption. Recommendation: name the class only.
- Folders created by older versions have the hourly cleanup of old versions turned off. Repairing them once would also undo a 0 set on purpose. Decided on 2026-12-26: leave them; they are cleaned on every tenth start.
- `Makefile` shared as a file of unknown type becomes `Makefile.bin`, as before. Recommendation: stop adding `.bin`.
- A database reset asked for while Syncthing hangs on starting ends that start by force after 60 seconds; an export in the same situation fails and leaves Syncthing alone ([PR 53](https://github.com/haziaferi/syncthing-fork-fork/pull/53)). Decided on 2026-12-26: keep both.
- The custom certificate screen still wants the certificate authority installed on the phone, although [PR 55](https://github.com/haziaferi/syncthing-fork-fork/pull/55) no longer needs it. Recommendation: leave it until the sync decides whether the feature stays.

### Process

23. **Require `resources` as a second check.** It needs no secret, its name does not change, and it is the only check that scans every fork text for banned words, emoji and capitals and that stops edits to upstream's text files. This is a ruleset change.
24. **Security updates should not wait for a sync.** Land a Syncthing or Go security fix within 7 days, and sync monthly. The fork ships Syncthing 2.1.7 and Go 1.27.4; the fixed versions, 2.2.0 and 1.27.5, came out on 2026-12-08.
25. **CodeQL.** An error-level alert was open through 46 merges, because the gate looks only at new alerts. [PR 55](https://github.com/haziaferi/syncthing-fork-fork/pull/55) closes it; check open alerts once a month, for example with the sync.

## Known, not fixed

- The Web GUI port check runs before a leftover Syncthing is ended (the next upstream sync fixes that), and from Android 10 it cannot see other apps' ports (the sync does not).
- Stopping Syncthing waits on the main thread without a limit (`Util.killProcess`). Rare, needs its own change.
- A restart in the background on Android 12 or later may crash at `startForeground()`. Not proven.
- Five entries in upstream's `locales_config.xml` use invalid tags (`pt-rBR`), so Android's per-app language list cannot offer them. The help link on the custom certificate screen gives 404. Both are in upstream's files.
- All fork texts exist only in English and Italian. The other 37 languages show English on reworked screens.
- Lint warnings grew from 5 to 20 in a month, and the fixes add 4 more. All are style warnings in fork code.
- If the photo file cannot be created, the camera screen stays empty.
- Ignore on a request does nothing while Syncthing is not running, although the notification closes.
- Two shared files with the same name still go to one target.
- Three files say that code in them comes from Stack Overflow answers (`SyncthingTrustManager.java`, `Util.java`, `WebGuiActivity.kt`). Their licence needs a check.
- `reason_wifi_without_internet` was added to upstream's `strings.xml` instead of `strings_fork.xml`.
- If one of the app's first requests to Syncthing fails while the app still shows "Starting", the app can stay there.
- Exit during a start waits on the main thread until Syncthing has ended.
- A restore of an automatic backup that gives up because the app was closed leaves no message. The old configuration stays.
- While an export or a restore runs, the notification says "Paused by your rules", which is not the reason.
- Folder and device screens can still save to `config.xml` while a restore replaces it.
- An export to storage that never answers keeps Syncthing stopped until the app's process ends. A restore does so only if the storage of a synced folder does not answer.
- A restore that cannot begin because the phone is full gives no reason. Nothing is lost.
- On Android 7.0 the app talks to Syncthing over plain HTTP on the phone itself, because of an Android fault.
- Two settings changed within the same fraction of a second can undo each other, because Android reports each save a moment later (upstream's `SharedPreferenceFlow.kt`).
- An export made in the 10 seconds after every tenth start stores a cleanup interval of 2 seconds for old file versions.
- Turning the phone while a device's screen is open can give every folder the switch and password of the last one in the list, and saving then shares or unshares folders. Older than the fork's changes; it needs its own fix.
- On Android 6 to 8.1 a VPN does not say which network it runs over, so "Wi-Fi only" can still sync over mobile data there.
- Location allowed in Android's own settings is noticed at the next screen-on, the 15-minute re-check or the next return to the main screen. [PR 60](https://github.com/haziaferi/syncthing-fork-fork/pull/60) closes this for the run conditions screen.

## Upstream

43 commits behind. Upstream's tip is a Syncthing release candidate that needs TLS 1.3 for the local connection, so on Android 6 to 9 the app could not connect to Syncthing and would stay on "Starting" (7.0 is spared, because it uses plain HTTP). **Sync to `4ef0b4cc`, one commit short of the tip** (Syncthing 2.2.0, Go 1.27.5).

At `6e15de44` a trial merge gives five conflicts: `RunConditionMonitor.java`, `SyncthingService.java`, `SettingsCustomCertificateScreen.kt`, `SettingsNavigation.kt` and `SettingsUserInterfaceScreen.kt`.

Once the pull requests above are merged, nine more files conflict: `ApiRequest.java`, `SyncthingTrustManager.java`, `Gui.java`, `ConfigXml.java`, `Util.java`, `WebGuiActivity.kt`, `network_security_config.xml`, `CertificateValidator.kt` and the wiki page on custom certificates. [PR 50](https://github.com/haziaferi/syncthing-fork-fork/pull/50) and [PR 55](https://github.com/haziaferi/syncthing-fork-fork/pull/55) say what to keep in three of them.

Of the first five, three need thought:

| Where | What to do |
|---|---|
| `RunConditionMonitor.java` | Keep the fork's network code, and carry upstream's minimum battery level into `DeviceConditions` and `RunConditionEvaluator`. Keeping only the fork's side makes the new setting do nothing. |
| `SyncthingService.java` | Take upstream's removal of the custom certificate code and keep the fork's other changes. |
| Custom certificate screen | Upstream removed the feature. A user with a CA-signed certificate would stay on "Starting", so keep the exact certificate check from [PR 55](https://github.com/haziaferi/syncthing-fork-fork/pull/55). |

Steps:
1. Decide: stop at `4ef0b4cc`; the certificate feature goes or stays; the battery rule (it changes run-conditions R02 and R11); upstream's `SECURITY.md` and Copilot file.
2. Branch `sync/upstream-YYYY-MM-DD`, `git merge 4ef0b4cc`, resolve the conflicts listed above.
3. Remove `CertificateCheckTintTest` and the certificate row in ui-design R10 if the feature goes.
4. Give the battery reason its words in English and Italian (ui-design R21).
5. On Android 17, let the notification's Exit and the Device ID shortcut run before upstream's new permission redirect.
6. Refresh the resource baseline on the branch. The check skips it there and would then fail on `main`.
7. Test on phones: Web GUI over HTTPS with remote access on and off, a restore with an HTTPS pair, the battery limit, and one phone on Android 9 or older.
8. Merge with a merge commit.

## The rules

160 rules and rulings were tested. The owner's rulings are mostly sound.

| Set | Holds | Keep, correct the text | Change | Retire |
|---|---|---|---|---|
| Run conditions | 0 | 9 | 4 | |
| Automatic backup | 5 | 11 | 6 | |
| Screens, wording, glance surfaces | 9 | 23 | 11 | 1 |
| Design rulings | 25 | 6 | 4 | |
| CLAUDE.md, CONTRIBUTING.md, conventions | 25 | 17 | 4 | |

The changes that matter most:
- **run-conditions R07** (which network counts): right, but it does not say how to read a VPN, and the code guessed. [PR 56](https://github.com/haziaferi/syncthing-fork-fork/pull/56) follows the VPN's own transports; the rule should say so.
- **run-conditions R11** (charging stays as it is): it protects a five-second freeze.
- **auto-config-backup R11** (keep 5): a count without days loses the backups a user wants after a bad week.
- **ui-design R33** (4 characters): too weak for a file other apps can read.
- **ui-design R44** (asking again for a permission): leaves out onboarding, the one place where a refusal locks the user out.
- **ui-design R35** can be retired: its four changes are in the other specs.
- **CLAUDE.md, updates arrive through syncs**: gives security fixes no deadline, and the route has not been used yet.

## Phone tests

OnePlus LE2123 (Android 14) and A6013 (Android 11), `.debug` build of `6e15de44` beside the release app, no SIM.

| Test | Result |
|---|---|
| Wi-Fi drop of 6.7 s keeps syncing; a longer one stops after about 10.5 to 10.9 s; back within 2 to 5 s (run-conditions R09) | passes on both |
| Pause, then Follow rules (ui-design R25) | passes |
| Lock screen shows the word only (R24) | passes |
| Four shortcuts with short labels (R27) | passes |
| Automatic backup: password dialog, encrypted archive with all six files, status text | passes |
| Restore while Syncthing runs | passes |
| Broadcast from another app with the setting off is ignored | passes |
| **Web GUI "Shutdown"** | **fails on both: no process runs, and the notification and Status say "Running"** |

The same phones with all fixes in one build:

| Test | Android 14 | Android 11 |
|---|---|---|
| Web GUI "Shutdown": notification, toolbar and Status say "Stopped" | passes | passes |
| "Restart app" after that | passes | passes |
| Syncthing ended by force: crash notice, "Stopped", restart works | passes | not possible, Android refuses the command |
| Pause; Follow rules, Pause and Follow rules again while it starts | passes | passes |
| Wi-Fi drop of 7 s keeps syncing, a longer one stops after about 10.7 s, back within 4 to 6 s | passes | passes |
| The Web GUI opens with the exact certificate check | passes | passes |
| Sharing a file into the app opens the save dialog with the right name (nothing was saved) | passes | passes |
| Export, export again, restore that export: Syncthing restarts, same keys, no temporary file left | passes | not run: no backup password is set there |
| Leaving the app with Exit during a 2.5-minute export and opening it again: Syncthing waits, then starts by itself when the export ends ([PR 53](https://github.com/haziaferi/syncthing-fork-fork/pull/53)) | passes | not run |
| Toolbar icon and status bar can be read ([PR 57](https://github.com/haziaferi/syncthing-fork-fork/pull/57)) | by day | by night |

After the shutdown, Status still says "stopped because of an error" (decision 19).

## Withdrawn

- "An import overwrites the backup status": it does not, `ConfigArchive.CACHE_PREFS` holds those keys.
- "A backup without a device tag can delete other phones' backups": the writer always has a tag.
- "The debug tag leaked by the app in the log": it came from the audit's own command.
- Seven sentence findings in `GlanceSurfaces.kt`, `ContrastFloors.kt`, `strings.xml` (three), `WidgetModelTest.kt` and `StoragePermissionCapTest.kt`: the text already limits its claim.
- "Replacing the Web GUI certificate during a long export is rolled back": the screen cannot be opened while an export runs.

## Not reviewed

- Syncthing's Go code, and the code of the app's libraries.
- The vendored colour library under `theme/mcu`.
- Mobile data, roaming and handover on a phone (no SIM), Android TV, and every Android version except 11 and 14.
- A signed release build at run time. The release variant was only compiled.
- The dialogs at large text sizes on a phone; unit tests cover them.
- The two key fixes of [PR 55](https://github.com/haziaferi/syncthing-fork-fork/pull/55) on a phone: a phone-to-phone transfer, and an app that poses as Syncthing.
- The quality of translations other than the new Italian texts.
- Legal advice: the licence points are a reading of the licence texts.
