# Fresh-eyes audit, 2026-12-25: every rule on trial

Goes with [fresh-eyes-2026-12-25.md](fresh-eyes-2026-12-25.md). Each rule was tested against the code, Android's documentation and concrete cases in which it could fail. A second reviewer then defended the rules that were challenged, and looked for cases that break the ones that passed. This file proposes; the specs decide. No rule text was changed.

- **holds**: nothing to change.
- **keep, correct the text**: the decision holds; its wording, evidence or check needs a correction.
- **change**: the rule leads to a wrong result somewhere, or misses a case that matters.
- **retire**: its work is done.

'Built' says how much of the rule the code at `6e15de44` follows. 'Set by' comes from the rule's `Since` line. Names such as `R20` in the proposed texts belong to the same spec unless another one is named.

## Run conditions

| Rule | Name | Set by | Built | Verdict |
|---|---|---|---|---|
| R01 | Jobs and how often | builder | partly | keep, correct the text |
| R02 | Scope | owner | scope only | keep, correct the text |
| R03 | Network callbacks | owner | built | keep, correct the text |
| R04 | Re-check when a callback is missed | owner | built | keep, correct the text |
| R05 | Network snapshot | owner | partly | change |
| R06 | Physical networks under a VPN | builder | built | keep, correct the text |
| R07 | Which network counts | owner | contradicted by code | change |
| R08 | Metered, roaming and network name | owner | built | keep, correct the text |
| R09 | Stop delay | owner | built | keep, correct the text |
| R10 | Explaining why it is not running | owner | partly | change |
| R11 | Charging detection stays as it is | owner | built | change |
| R12 | Sharing a hotspot from this phone | builder | partly | keep, correct the text |
| R13 | Test plan | owner | process rule | keep, correct the text |

### Proposed text

- **R01, Jobs and how often** (keep, correct the text, set by builder). The jobs stay as they are. Evidence: 'Upstream issues researchxxl/syncthing-android#350, #123 and #487 there, read 2026-12-25.' Rewrite the introduction as: 'Before this spec (71fca13c) the app relied on CONNECTIVITY_ACTION and read one network.'
- **R02, Scope** (keep, correct the text, set by owner). Keep the list and the Not line. Change only the opening: 'This spec covers network detection: Wi-Fi, mobile data, Ethernet, VPN, metered, roaming and the Wi-Fi name. Charging (except R11), power saving, the time schedule, auto-sync and the order of the checks are not set here.' Acceptance: 'blockingChecks_areEvaluatedInOrder passes.'
- **R03, Network callbacks** (keep, correct the text, set by owner). Replace 'registered for every network' with 'registered with Android's default network request, which leaves out VPNs, restricted networks and local networks'. Replace #405 with #350. The API 23 limit goes in R04 with the other limits.
- **R04, Re-check when a callback is missed** (keep, correct the text, set by owner). The rule is unchanged. Replace researchxxl/syncthing-android#405 with #350 there, and add to Evidence: 'Known limits, from source: before API 28 the start of roaming gives no callback, so it is noticed at the next screen-on or within 15 awake minutes. On API 23 the same holds for a switch of the default network. On API 31+ a Wi-Fi name hidden when the callback fired stays hidden until the next capability callback.'
- **R05, Network snapshot** (change, set by owner). Rule: 'The snapshot lists every connected network that is not a VPN and has NET_CAPABILITY_INTERNET, plus the default network whatever its capabilities, unless that is a VPN.' Acceptance adds: 'A mobile network without INTERNET that is not the default is left out; a Wi-Fi with INTERNET but not validated is kept.' Remove the 'Today a VPN is the active network' evidence line.
- **R06, Physical networks under a VPN** (keep, correct the text, set by builder). Keep the rule and the measurements. Drop the path of the working log, which is not in the repository. Add to Evidence: 'AOSP ConnectivityService.applyUnderlyingCapabilities merges the transports of the underlying networks into the VPN's.' State the Android 9 boundary only if R07 relies on it; that boundary is not checked.
- **R07, Which network counts** (change, set by owner). Keep the rule and add: 'When a VPN is the default network, the kind comes from the VPN's own transports. If it names none or several, the kind is picked in the order Ethernet, validated Wi-Fi, mobile, Wi-Fi without internet.' (Decided on 2026-12-26: a VPN that names both Wi-Fi and mobile keeps counting as Wi-Fi. The audit had proposed mobile.) Add a Values row: 'another kind carries the traffic: neither Wi-Fi nor mobile; does not run'. Acceptance adds unit tests for a VPN over mobile beside a validated Wi-Fi (mobile) and a VPN over Wi-Fi beside mobile (Wi-Fi). Fix this one first.
- **R08, Metered, roaming and network name** (keep, correct the text, set by owner). The rule is unchanged. Acceptance: 'an unmetered Wi-Fi under a VPN marked metered runs under "unmetered Wi-Fi only"'. Why: '... which is not the Wi-Fi when a VPN carries the traffic (researchxxl/syncthing-android#350)'. Remove researchxxl/syncthing-android#345.
- **R09, Stop delay** (keep, correct the text, set by owner). Text only: 'A change of Run anyway, Pause or Follow rules and the end of a time-schedule window act at once' replaces the force-stop sentence. Add the missing 2026-12-09 history row. Add to Why: 'Up to 10 seconds on a disallowed network is the accepted cost (R01).' No roaming exception for now; the owner can ask for one.
- **R10, Explaining why it is not running** (change, set by owner). No new reason. Add to the rule: '"No Wi-Fi" is given only when no Wi-Fi is connected. When a Wi-Fi with internet is connected but mobile data carries the traffic, the mobile data reason stands alone.' Acceptance: 'A Wi-Fi without internet beside mobile data gives its own reason; a validated Wi-Fi beside mobile data does not give "No Wi-Fi".' Refer to rows by name, not number.
- **R11, Charging detection stays as it is** (change, set by owner). Rule: 'The charging source and receivers stay as they are. After a plug or unplug, the check runs 5 seconds later through the handler, without blocking the main thread.' Acceptance: 'A unit test sees the check 5 s after the broadcast, and RunConditionMonitor has no sleep.' Correct the note on upstream issue 58 (researchxxl/syncthing-android#58) in R02 and R11.
- **R12, Sharing a hotspot from this phone** (keep, correct the text, set by builder). The rule is unchanged. Why: 'Syncing with devices elsewhere would use this phone's mobile data. Android 15+ can report the hotspot as a local network, and R05 leaves it out.' Acceptance: 'A Wi-Fi network with LOCAL_NETWORK and without INTERNET is not in the snapshot.' No separate code is needed once R05 and R07 are fixed.
- **R13, Test plan** (keep, correct the text, set by owner). Rule: 'Each level below passes before a pull request that changes R03 to R10 is merged. A phone check that cannot be done is named in the pull request with its reason, and is closed before the first release.' Keep the Not line. Try a CI emulator run once for Wi-Fi to mobile and roaming, and add it as a level only if it proves stable.

## Automatic backup

| Rule | Name | Set by | Built | Verdict |
|---|---|---|---|---|
| R01 | Jobs and how often | builder | partly | keep, correct the text |
| R02 | Feature in scope, interface by discussion | owner | built | keep, correct the text |
| R03 | Included files | builder | built | keep, correct the text |
| R04 | Same layout as the manual export | builder | built | holds |
| R05 | Encryption of the private key | owner | built | keep, correct the text |
| R06 | Settings file format | owner | built | holds |
| R07 | Backing up while Syncthing runs | builder | built | keep, correct the text |
| R08 | Atomic config writes | builder | built | holds |
| R09 | Backup folder | owner | built | keep, correct the text |
| R10 | Writing and checking a backup | owner | partly | change |
| R11 | Retention | owner | built | change |
| R12 | File names | owner | contradicted by code | change |
| R13 | Trigger | owner | partly | change |
| R14 | No backup during import or export | builder | built | keep, correct the text |
| R15 | Off by default | owner | built | holds |
| R16 | Feature settings and status | owner | built | keep, correct the text |
| R17 | Settings and restore controls | owner | partly | change |
| R18 | Test plan | builder | process rule | keep, correct the text |
| R19 | Password removed or changed | builder | built | change |
| R20 | Off-device upload | builder | scope only | holds |
| R21 | Backing up synced data | builder | scope only | keep, correct the text |
| R22 | Runtime preference keys | owner | partly | keep, correct the text |

### Proposed text

- **R01, Jobs and how often** (keep, correct the text, set by builder). Change row 1's 'Done when' only: "the newest automatic backup holds the configuration as it was no more than 60 minutes ago (R13), or the app shows that a change is waiting or a backup failed". Leave rows 2 and 3 as they are.
- **R02, Feature in scope, interface by discussion** (keep, correct the text, set by owner). Rule: "Automatic config backup is built in this fork. Its behaviour is settled in R17. The layout and wording of its controls are in the ui-design spec, R28 to R34; the first version is a working layout, and a later design pass with the owner refines it." Keep the Why. In R17, point to ui-design R28 to R34 instead of 'the design pass (R02)'.
- **R03, Included files** (keep, correct the text, set by builder). Keep the Rule and the table. Why: "The index describes files on this phone, so on a new or reset phone the import resets it anyway (upstream b9618ac6). It is also the largest item by far, and copying it consistently would mean stopping Syncthing. The cost: every restore starts with an empty index, so all folders are scanned again." In Evidence, name `exportConfigGated()` and `ConfigImporter.itemsToReplace()` instead of line numbers.
- **R05, Encryption of the private key** (keep, correct the text, set by owner). Leave R05's Rule, Acceptance and the no-Keystore part. Add to Why: "The encryption is only as strong as the password. zip4j fixes the key derivation at 1,000 iterations, so one graphics card tries every 4-character password in less than a minute." The minimum length and the warning belong to ui-design R33; see its entry.
- **R07, Backing up while Syncthing runs** (keep, correct the text, set by builder). Keep the Rule. Acceptance: "On the next device run, a folder setting is changed while Syncthing runs, and the plan's log records the service state before, during and after the backup that follows; it is `ACTIVE` each time." Add no unit test. In Evidence, name `exportConfigGated()` instead of `SyncthingService.java:853`.
- **R09, Backup folder** (keep, correct the text, set by owner). Rule, add: "After a change of folder, older backups stay where they are and are no longer listed or deleted." Why, first sentence: "The folder survives an uninstall and clearing the app's data, but not a factory reset, loss or theft: for those, a copy must have left the phone, for example because the user added the folder to a Syncthing folder (researchxxl/syncthing-android#240)." Keep the rest.
- **R10, Writing and checking a backup** (change, set by owner). Rule: "A file named `config-auto-*.zip` that this app wrote passed every step below." Step 2: "run the import's own checks on it (`ConfigImporter.stage`) with the backup password, in the work folder". New step 3: "write the file's bytes to disk (sync)"; rename and retention become steps 4 and 5. Drop the comparison with the live key files, since R14 already discards a run during which the files were swapped. Acceptance, add: "an unreadable settings entry fails the check". Implementation note: stage() keeps 50 MiB of internal storage free, so with less than that free it must record 'out of space', not 'failed its check'. Add a history line for PR #45.
- **R11, Retention** (change, set by owner). Owner's decision. Rule: "For its own device ID, a phone keeps its newest 5 automatic backups, plus the last one of each of the 7 most recent earlier days (UTC) that have one, so at most 12." The rest is unchanged. Acceptance, add: "ten backups made in one day leave the last backup of each of the 7 earlier days in place". Limit: with a change every day this reaches back about 12 days, not 8 weeks. Replace 'Five backups take a few hundred KB' with a measured size. The text 'keeps 5' in ui-design R28 changes with it.
- **R12, File names** (change, set by owner). Rule, add: "A stamp more than 24 hours ahead of the clock is not trusted: such a backup counts as the oldest for naming, retention and the restore list." Acceptance, add: "with five of this phone's backups stamped a year ahead, a new backup is named by the clock, orders newest, and is still there after the next backup". Also add to R16: "A last-success time later than the clock counts as no success", with a test that a failure recorded after the clock is corrected is shown. Add a history line for PR #45.
- **R13, Trigger** (change, set by owner). Rule, first sentence: "The backup job becomes due 10 minutes after the last change, and no later than 60 minutes after the first change it has not yet covered; Android may run it later while the phone sleeps." Add: "It survives a reboot. A waiting change with no job pending is scheduled again when the app or its service starts, and when the user returns to Status or the backup screen." In the events table, add 'storage space freed' to the fixes. Leave out the daily retry, since the line above covers those cases. Not: "A fixed interval, as researchxxl/syncthing-android#240 asked and researchxxl/syncthing-android#413 offered beside export on change: ...". Acceptance: one test each for a start with a waiting change and no job, a return to Status after access is granted, and a return after space is freed.
- **R14, No backup during import or export** (keep, correct the text, set by builder). Rule: "No automatic backup is kept while an import, a pending rollback, a manual export, or a replacement or reset of the Web GUI's HTTPS certificate is in progress. A job that finds one, or is overtaken by one, keeps nothing, records no failure and runs again 10 minutes later." Drop the certificate case if the fork takes upstream's removal of that feature (d9ee0c9e). Add a history line for PR #45.
- **R16, Feature settings and status** (keep, correct the text, set by owner). Rule: "The feature keeps the settings below in the app's shared preferences. An automatic backup leaves out the keys marked as status; a manual export still writes them. An import never overwrites them, as it never overwrites the export path and the backup password (`ConfigArchive.applyPrefs`)."
- **R17, Settings and restore controls** (change, set by owner). Keep R17 as one rule and keep the notification row. Status row, add: "'Up to date' needs a backup of this phone in the folder; when one was made but none is left there, a new backup is scheduled and the status is the one ui-design R29 gives for that case". Turning off, add: "the failure row and the Status card go away, except the 'password removed' one (R19)". Fix the code for both, with a unit test each. Run and log the device check that PR #41 left open: a restore with Syncthing stopped by its run conditions, and one with them met.
- **R18, Test plan** (keep, correct the text, set by builder). 'Each level passes before a pull request that changes this feature is merged. The device level is needed when R07 or R17 changes, or when the way backup files are written to storage changes.' Run R17's stopped-Syncthing restore from #41 before the first release.
- **R19, Password removed or changed** (change, set by builder). Rule: "If the backup password is cleared while the feature is on, the feature turns itself off and records the reason. When a password is set again, from any row, the feature turns back on and backs up at once, as it already does from the failure row. If the password changes, new backups use the new password, and older backups keep the old one." Acceptance, add: "after a removal, setting a password from the password row turns the feature on, and after the next good backup Status shows no card". ui-design R32's 'leaves automatic backup as it is' gets this one exception. Owner's question: should a removal in the dialog, which already warns that automatic backup turns off, record a failure at all?
- **R21, Backing up synced data** (keep, correct the text, set by builder). Why: "Synced files are recovered from the other devices, except changes that had not synced yet. A folder's ignore list (`.stignore`) is not: it is stored in the folder and never synced, and a backup does not hold it. The index is excluded by R03." If the owner adopts a rule that backs up ignore lists, point to it here and drop 'and a backup does not hold it'.
- **R22, Runtime preference keys** (keep, correct the text, set by owner). Add a row: `localDeviceID` \| `PREF_LOCAL_DEVICE_ID` \| `ConfigXml`, when the cached ID is empty; add the key to AutoBackupPrefs.RUNTIME_KEYS. Rule, last sentence: "Except for the status keys (R16), they are still written into the backup." Name classes instead of line numbers under 'Written by'. Acceptance, add: "every key an import drops as cached state (`ConfigArchive.CACHE_PREFS`) is a runtime key". User impact: none expected. Separate note on the HOLDS rules: this spec has only five (R04, R06, R08, R15, R20), not ten. I tried to break all five from the code and found no counterexample. R08 also holds for Syncthing v2.2.0 and v2.2.1-rc.1, whose config wrapper still calls CreateAtomic, with the same sync and rename.

## Screens, wording and glance surfaces

| Rule | Name | Set by | Built | Verdict |
|---|---|---|---|---|
| R01 | Jobs and how often | owner | partly | keep, correct the text |
| R02 | Scope of the design pass | owner | process rule | holds |
| R03 | Purpose profile and registers | owner | partly | keep, correct the text |
| R04 | Colour source | owner | partly | keep, correct the text |
| R05 | Brand palette | owner | built | keep, correct the text |
| R06 | Status shown by more than colour | owner | partly | keep, correct the text |
| R07 | Typography | owner | partly | keep, correct the text |
| R08 | Shape | owner | partly | holds |
| R09 | Density | owner | partly | keep, correct the text |
| R10 | One token set for both stacks | owner | partly | keep, correct the text |
| R11 | Icons | owner | partly | keep, correct the text |
| R12 | Main navigation | owner | not built | change |
| R13 | Top bars | owner | partly | keep, correct the text |
| R14 | Dialogs | owner | contradicted by code | keep, correct the text |
| R15 | Settings root order | owner | built | keep, correct the text |
| R16 | Per-folder and per-device run conditions | owner | built | holds |
| R42 | Screen-by-screen allocation | owner | process rule | holds |
| R44 | Asking again for a permission | owner | partly | change |
| R41 | Fork-owned strings and themes | owner | built | keep, correct the text |
| R17 | Wording style | owner | partly | keep, correct the text |
| R18 | Terms | owner | partly | keep, correct the text |
| R19 | Paths and long values | builder | built | keep, correct the text |
| R20 | Run-state words | owner | built | keep, correct the text |
| R21 | Reasons | owner | built | change |
| R22 | Help for beginners | owner | not built | holds |
| R23 | Status destination | owner | built | keep, correct the text |
| R24 | Persistent notification | owner | built | change |
| R25 | State button | owner | built | change |
| R26 | Home-screen widget | owner | partly | keep, correct the text |
| R27 | Launcher shortcuts | owner | built | holds |
| R28 | Backup screen layout | owner | built | holds |
| R29 | Automatic backup status | owner | built | change |
| R30 | Backup failure row | owner | built | holds |
| R31 | Restore list and dialogs | owner | built | change |
| R32 | Manual export and import feedback | owner | partly | change |
| R33 | Backup password dialog | owner | built | change |
| R34 | Backup on Status and in the notification | owner | built | change |
| R35 | Changes to other specs | owner | process rule | retire |
| R36 | Floors and targets | owner | partly | keep, correct the text |
| R37 | TV parity | owner | partly | keep, correct the text |
| R38 | Test plan | owner | process rule | keep, correct the text |
| R39 | Web GUI content | builder | scope only | holds |
| R40 | Restore during onboarding | owner | scope only | keep, correct the text |
| R43 | Live state on the Run conditions screen | owner | built | change |

### Proposed text

- **R01, Jobs and how often** (keep, correct the text, set by owner). Fix only what is false or missing. Section 1 introduction, first sentences: 'Before this spec the app had two visual systems (Compose on Material 3, XML on AppCompat), and the run decision was explained on one tab only.' Drop 'coming' before 'widget and shortcuts' (both landed in 7ce1b970). First table row, Surface cell: 'notification, tiles, widget; on Android TV, Status'. Leave the Rule sentence as it is.
- **R03, Purpose profile and registers** (keep, correct the text, set by owner). Acceptance: 'On Status and the widget, a pause by the user's rules shows no error colour, and no warning colour except on a reason that R21 marks as needing attention. A fault shows the error role with an icon and an action. The notification and the tile show the difference by word, and the tile also by icon.' Safety net row, Triggered state: '0.6 on a fault card at the first failed backup (R34), and on the notification after 7 days'.
- **R04, Colour source** (keep, correct the text, set by owner). Rule: 'The brand palette (R05) is the default on every Android version, light or dark by the app's Theme setting, which follows the system unless changed. On Android 12 and later, "Use wallpaper colours" replaces it on Compose screens and the widget. The main screen (with Status, the drawer and the Device ID dialog) and the XML screens keep the brand palette until they move to Compose (R02), because Material Components applies wallpaper colours to Views only at the standard contrast level.' Keep the sentence on contrast levels. Ask the owner whether the switch's summary should also say that the main screen keeps the app's colours.
- **R05, Brand palette** (keep, correct the text, set by owner). Brand mark row: '3.5:1' light, '5.1:1' dark, in SPEC.md R05 and in direction.md's palette table, which has the same wrong figures. Not line: 'white text on it is 2.6:1' (computed 2.63). Add the brand mark to BrandSchemeTest. No note under the table.
- **R06, Status shown by more than colour** (keep, correct the text, set by owner). Keep the Rule and Acceptance. Add one Values row: 'notification: the word; its icon stays the app's'. Fix now as an R36 defect, without waiting for the navigation rework: on the main screen, replace the three dots with the existing fork_ic_state_* icons in the toolbar's text colour, with the R20 word as content description. Give the sync progress ring the same colour: circular_progress_bar.xml uses the same #76ff03. Test 3:1 for both on fork_primary, light and dark. A single new dot colour would not be enough, because colour is all that tells the dots apart. All of this is computed from source; check it on a phone.
- **R07, Typography** (keep, correct the text, set by owner). Acceptance: 'The CI resource check finds no textSize literal in layouts and no fontSize override in Compose outside the theme beyond .github/fork-resource-baseline.txt, whose counts only fall.' Evidence: OnboardingScaffold.kt lines are now :528 and :618. Do not extend the check to styles.xml.
- **R09, Density** (keep, correct the text, set by owner). Add one Values row: 'settings rows of 3 or more lines: text + 25 dp Standard, text + 12 dp Compact, because the settings library takes one padding for every row'. Add to Evidence: 'Folders and Devices are XML screens and follow the setting when they are reworked (R02).'
- **R10, One token set for both stacks** (keep, correct the text, set by owner). Acceptance: 'The CI resource check finds no colour literal in layouts or in Kotlin outside the theme beyond its baseline, whose counts only fall.' Table: mark the fragment_status.xml row 'no longer shown; file kept to keep syncs clean'. Drop the certificate row: the colours already use the status roles (checkTint in SettingsCustomCertificateScreen.kt). Do not extend the check to drawables; the one on-screen drawable literal is fixed under R06.
- **R11, Icons** (keep, correct the text, set by owner). Rule, first sentence: 'Icons are outlined vectors: Material Icons from material-icons-extended where the set has the glyph, otherwise a Material Symbols Outlined vector in a fork-owned fork_ic_* file.' Not: 'Moving every icon to Material Symbols now: no gain for the user. The Material Icons library is no longer maintained (developer.android.com, read 2026-12-25), so new glyphs come from Symbols.' Acceptance: 'A CI check finds no emoji or symbol character in the fork-owned string files, in an upstream string that a screen uses, or in code that builds UI text, beyond a baseline that only falls.' At the next sync, give the new About row a fork string: upstream's pizza_url_title holds emoji.
- **R12, Main navigation** (change, set by owner). Rule: '... in that order, Status first; on Android TV, and in windows whose width and height are both above compact, it is a navigation rail.' A phone in landscape keeps the bar. Table: 'Web GUI (not on TV), Restart, Exit'. Glossary: 'Status destination: the Status page, today a tab and the first navigation item once R12 is built'. The rail in large windows extends ruling 10, so the owner decides it. Offer opening on the Status tab when Syncthing is not running as a separate small fix, not as rule text.
- **R13, Top bars** (keep, correct the text, set by owner). Add a row: 'every screen on Android TV: small, title only; the remote's Back key goes back'. Rule, last sentence: 'The back control is labelled "Back".' Fix SyncthingActivity.java:46 now with R.string.back, which 30 of the 38 translations already have. The main screen is not affected, because its drawer toggle sets its own label.
- **R14, Dialogs** (keep, correct the text, set by owner). Acceptance: 'No new dialog activity is added. In a dialog that asks the user to confirm an action, the confirm button names the action; "OK" is used only on a notice or a picker. The CI resource check counts android.R.string.ok, android.R.string.yes and R.string.yes, and the count only falls.' Fix now, with fork strings: Override changes, Revert changes, Delete folder, Delete device and the drawer's Restart. Override and revert come first, because they undo file changes. The rest wait for their screens.
- **R15, Settings root order** (keep, correct the text, set by owner). Why: 'Ordered by how often each entry is opened, except Backup and restore, which the owner placed second (ruling 27).' Delete 'Today only Run conditions and Syncthing options have summaries (...)'. Do not write 'because losing the setup costs the most' unless the owner confirms that was the reason.
- **R44, Asking again for a permission** (change, set by owner). Rule: extend the list with 'the Grant buttons in onboarding, and the backup screen's "Allow storage access" up to Android 10'. Add: 'Notifications and local network access are never a condition for opening the app: their onboarding pages offer "Not now", and a refusal is remembered, so the page does not return at every launch.' Not: 'A second explanation in onboarding: the page is one. Once Android stops prompting, its Grant button still opens the settings dialog.' Acceptance, add: 'On Android 13 or later, refusing notifications twice in onboarding still lets the user continue, and Grant then shows "Notifications are off" with "Open settings".' Change OnboardingActivity's skip check and ShortcutActivity.onboardingDone() together. At the next sync, do not take upstream's new redirect in MainActivity.onResume (488626d3) as it is. Ask the owner how Status should show a refused local network permission. Log PR #43's phone test, for which I found no result.
- **R41, Fork-owned strings and themes** (keep, correct the text, set by owner). Rule, first sentence: '...; upstream's strings, themes and colours files stay unchanged, and a colour is overridden in values-v23 or values-night-v23. Another upstream resource, such as a layout, is edited only where a rule or a security fix needs it, in the smallest change.' Why: '38 translations'. No extra 'known cost' sentence.
- **R17, Wording style** (keep, correct the text, set by owner). Leave the Rule and Acceptance text. Add 'click' to _WORDING_RE in .github/scripts/fork_resource_check.py, with a test. Sentence case and spelling stay a review matter.
- **R18, Terms** (keep, correct the text, set by owner). Acceptance: 'A CI check finds none of WiFi, Web UI, WebUI, web GUI, config, whitelist, specified, sync conditions, remote device or the old app names in the fork-owned string files. The phone and device distinction and path roots are checked in review.' Add 'specified' and 'remote device' to the pattern; no fork string has them today. Table, phone row: add 'or a wording that needs neither, such as "Storage is full"', for new strings. Do not add TV or tablet variants.
- **R19, Paths and long values** (keep, correct the text, set by builder). Leave the Rule text. When R36's missing 320 dp and 200% test is written for the backup screen, have it also check that the path lines end at '/' or a space. Ask the owner to confirm R19, because it is marked 'builder'. Note for the Folders rework (R42): folder rows still shorten roots to '[int]' and '[ext]' (FoldersAdapter.getShortPathForUI), which this rule does not allow.
- **R20, Run-state words** (keep, correct the text, set by owner). Keep the seven words. Add one row: \| app exited, no service \| "Not running" (on the tile and widget under the title "Syncthing", R25, R26) \| - \|. Reason: status/RunStateCard.kt:87-98 already shows "Not running" on Status and cites R20 for it, but R20 has no such word. Change the Replaces cell of "Stopped" to: "Terminated", "Crashed" as the run state; the one-off crash and storage-access notifications keep upstream's words until a rule covers them. Do not widen R20 to those notifications without a separate owner decision.
- **R21, Reasons** (change, set by owner). Keep the table and change only rows whose words can be false. (1) Location: the evaluator returns one reason for both 'location off' and 'permission missing' (RunConditionEvaluator.java:360-373), but the text blames location being off and the action opens only the location switch (StatusFragment.kt:180-188). Split it: location off keeps today's text and "Turn on location"; permission missing or too narrow gets short "Can't read the Wi-Fi name", long "You run Syncthing on selected Wi-Fi networks only, and Android hides the Wi-Fi name until you allow location access.", action "Allow location", using R44's flow. (2) Flight mode row: short "No network, which you allowed", long "Running without a network connection, which you allowed." This matches the setting title "Run without network connection" and is also true out of coverage. (3) Order: when Wi-Fi is connected, a Wi-Fi reason comes before "No mobile data". Today an unlisted or metered Wi-Fi shows "Paused - No mobile data" at a glance. (4) Add the Stopped row that is already built (fork_reason_stopped_long). (5) Acceptance: check every values folder that has a strings_fork.xml, because RunReasonsTest.kt:101 hard-codes "it". "On Wi-Fi or Ethernet" as the short form is optional and low value. The owner approves the new words; Italian goes in the same PR.
- **R23, Status destination** (keep, correct the text, set by owner). Add two rows that document built behaviour: \| Stopped \| the word, the long reason, "Restart app" (asks first); no "Open", since the user is already on Status \| and \| app exited \| "Not running", muted icon, no button \|. A link from a pause reason to the Run conditions screen is a new feature, not a correction. Ask the owner about it; I recommend it as a separate text button "Run conditions" on "Paused by your rules". It does not change the run state, so R25's one-button rule still holds.
- **R24, Persistent notification** (change, set by owner). The false "Up to date" claim stands as a defect. NotificationContent.kt:29-35 and WidgetModel.kt:72-77 say it whenever completion is 0 or more, and LocalCompletion.java:157-158 forces an idle folder to 100% while :102 skips paused folders. So a folder with failed files, or a phone with every folder paused, reads "Up to date" while Status shows a fault card. New rows: "Up to date - 3 devices" only when no folder has a fault by R23's test, no unpaused folder still needs files, and at least one folder is not paused; a folder fault gives "1 folder couldn't sync" / "2 folders couldn't sync"; otherwise (every folder paused, or a send-only folder with changes elsewhere) "3 devices connected". Reuse R23's test so the surfaces agree. Know its reach: in the pinned Syncthing v2.1.7 a file whose only source is offline is itself a pull error (lib/model/folder_sendrecv.go, errNotAvailable), so this line will be fairly common; keep the word "Running" and no error colour. Lock screen: replace the last sentence of the Values with "The notification's public version holds the word only. Android and the user's settings decide whether the lock screen shows it." Drop "Both persistent channels use private lock-screen visibility": Android's reference says channel lock-screen visibility is "Only modifiable by the system and notification ranker", and AOSP's PreferencesHelper replaces the app's value when it creates the channel. Acceptance: check the public version in a unit test instead of requiring the lock screen to show it.
- **R25, State button** (change, set by owner). Keep the rule. Correct only the Stopped row, which Status does not follow: \| Stopped \| "Open" (on Status: "Restart app", R23) \| opens Status (on Status: restarts the app after asking) \|, and add "except Stopped on Status" to the acceptance. Optional: "A forced choice stays until the user changes it, also after the phone restarts." The widget button that starts nothing when the app is dead is reported under direction:23.
- **R26, Home-screen widget** (keep, correct the text, set by owner). 2 x 1 row: "icon, the word (cut with an ellipsis when it doesn't fit), icon-only button; the short reason only where the width allows (accepted 2026-12-03)". At about 137-147 dp the row's promise of a visible reason was not met. Add a limit line: "If Android kills the app's process, the widget keeps its last state until the process starts again." A best-effort repair, a persisted periodic job that does not wake the phone, is optional and an owner decision. The "Up to date" line follows R24's new conditions.
- **R29, Automatic backup status** (change, set by owner). Add a row to R29: \| on, a backup was made but none of this phone's is in the folder \| "No backup in the folder · a new one is on its way" \|, and schedule a backup when the screen or a service start finds that state. Unit test: last success set, no entry with this phone's tag, expect that text and one scheduled job.
- **R31, Restore list and dialogs** (change, set by owner). The change stands. RestoreConfirmModel.kt:24-38 takes no origin, so restoring this phone's own backup says "this phone takes over that setup's device ID. Turn Syncthing off on the old phone first." when there is no old phone. New bodies: own tag: "Your setup is replaced with the one from 24 Nov 2026, 21:40. If the restore fails, nothing changes."; another tag, no tag, or the export file: "Your setup is replaced with the one from 24 Nov 2026, 21:40, and this phone takes over that setup's device ID. If another phone still uses that setup, turn Syncthing off there first. If the restore fails, nothing changes." Rename the second line "Newest" to "This phone's newest", because today a row marked "Newest" can sit below a later-dated one. Unit-test the body for each origin.
- **R32, Manual export and import feedback** (change, set by owner). Add a result row to R32: \| restore failed, old setup not fully put back \| "Restore failed. Your old setup will be put back when Syncthing next starts." \| "Restart app" \|, passed as its own result. Give the refused start its own notification text: "Your old setup couldn't be put back yet. Free some storage and restart the app. Don't clear the app's data." Unit test: a mover that fails in both directions gives this result, not "Nothing changed".
- **R33, Backup password dialog** (change, set by owner). The number is the owner's to change. Recommended: at least 12 characters for new passwords only, never on the restore field, because the fork is now for the public and the backup folder is readable by other apps and may be synced elsewhere. If 4 stays, stop implying that it is safe. Helper text: "At least 4 characters. Longer is safer: short ones can be guessed." Scale: hashcat forum results for the WinZip mode on a GTX 1080 Ti range from about 1.6 to 5 million guesses a second (read from a search result, not re-run). Four lowercase letters or digits are about 1.7 million combinations, so roughly a second; eight take days to weeks on that one card.
- **R34, Backup on Status and in the notification** (change, set by owner). Add to R34's values: \| old backups could not be removed \| the card reads "Old backups couldn't be removed" in place of "Backup failed", with the last good backup \|. Extend BackupFaultTest to check the title for every reason.
- **R35, Changes to other specs** (retire, set by owner). Retire it. All four changes are already in auto-config-backup R13, R15 and R17 and in run-conditions R10; nothing outside ui-design's SPEC and history cites R35; and its acceptance is "none". Move it to SPEC-history.md with the line "2026-12-25 - R35 - retired - its four changes are in the backup and run-conditions specs", with the owner named once approved. Do not reuse the number.
- **R36, Floors and targets** (keep, correct the text, set by owner). The floors stay; the acceptance changes, because it names checks that do not exist. There is no Compose test rule or ui-test dependency in the project, fontScale appears only in RunStateWidgetTest, and dk audit runs in no workflow. New wording: "A Robolectric test at 320 dp and font scale 2.0, in every language with a strings_fork.xml, finds no text with visual overflow on the backup rows and the Status cards; the theme contrast unit tests pass; ..." with the rest unchanged. DensityRowTest already shows that Compose layout can be measured in Robolectric, so no new framework is needed.
- **R37, TV parity** (keep, correct the text, set by owner). Keep the rule and make the acceptance something that can be run: "With D-pad key events only, every row of the backup screen and Status is reached and the focused row is visibly marked, checked on a phone or a TV; the navigation rail items once R12 is built." Add R37 to R38's table, where it is missing. Until a run is logged, state "TV not tested" in the spec or release notes, not in README.md, which is upstream's file.
- **R38, Test plan** (keep, correct the text, set by owner). Rule: 'Each pull request that changes a rule below passes that rule's levels. A phone check that has to wait is named in the pull request and closed before the first release.' In the table, add R33, R36 and R44 to the unit row, and add a line: 'TV (R37): not tested; no TV or TV emulator available.' Keep the emulator note, limited to the build computer.
- **R40, Restore during onboarding** (keep, correct the text, set by owner). Keep the boundary and replace the Why, which is now false: auto-config-backup R17 says the restore is available whether Syncthing runs or not (PR #41, 2026-12-08). New Why: "Onboarding is for a first setup; a restore needs storage access and a backup file already on the phone. Kept as a later idea." Put the question to the owner again with that new fact, because a new or wiped phone is the main case for a restore. A cheap step inside the boundary is one line in R22's "Where to begin" that points to "Restore a backup".
- **R43, Live state on the Run conditions screen** (change, set by owner). Keep the rule and correct the promise. Why: "The user sees a rule's effect without leaving the screen: at once when it lets Syncthing run, within the stop delay when it pauses it." Acceptance tolerance: stop delay plus 3 s, because the device run measured 9-13 s against today's limit of 12 s. Optional, for the owner: during the delay show "Running - pausing soon: On mobile data", which keeps the R20 word and tells the user the change was taken.

## The owner's design rulings

| Rule | Name | Set by | Built | Verdict |
|---|---|---|---|---|
| 1 | Use pattern: glance first | owner | built | holds |
| 2 | A stop by the user's rules looks calm | owner | built | holds |
| 3 | Android TV works by D-pad | owner | partly | keep, correct the text |
| 4 | Twelve axes, no harvest | owner | scope only | holds |
| 5 | Colour source | owner | partly | holds |
| 6 | Palette review | owner | process rule | keep, correct the text |
| 7 | Emoji dropped | owner | built | keep, correct the text |
| 8 | Sentence case, British spelling, one term list | owner | partly | holds |
| 9 | XML screens: one token set, no rewrite for looks | owner | partly | holds |
| 10 | Navigation bar, Status first, rail on TV | owner | not built | keep, correct the text |
| 11 | Shape defaults | owner | partly | holds |
| 12 | System font, Material 3 type scale | owner | partly | holds |
| 13 | Backup and restore in Settings | owner | built | holds |
| 14 | Backup card on Status only while failing | owner | built | change |
| 15 | Where the drawer items go | owner | not built | holds |
| 16 | After manual export or import | owner | built | holds |
| 17 | Backup screen after the critique | owner | built | holds |
| 18 | A fix starts a backup | owner | built | change |
| 19 | Up to date apart from Change waiting | owner | built | change |
| 20 | Restore in onboarding: not now | owner | scope only | holds |
| 21 | Standard and Compact density | owner | partly | holds |
| 26 | Top bars | owner | partly | holds |
| 27 | Settings order | owner | built | holds |
| 32 | Upstream sync: fork-owned resources | owner | built | keep, correct the text |
| 33 | Screen allocation | owner | process rule | holds |
| 34 | Override frequency | owner | built | holds |
| 22 | Run-state words (ruling) | owner | partly | holds |
| 23 | Widget button | owner | built | change |
| 24 | Widget size | owner | partly | holds |
| 25 | Shortcuts (ruling) | owner | built | keep, correct the text |
| 28 | Reasons (ruling) | owner | built | holds |
| 29 | Beginner help (ruling) | owner | not built | holds |
| 30 | Status layout (ruling) | owner | built | holds |
| 31 | Notification (ruling) | owner | built | holds |
| 35 | Live effect (ruling) | owner | built | holds |

### Proposed text

- **3, Android TV works by D-pad** (keep, correct the text, set by owner). Leave the ruling as it is. In SPEC R38, add R37 to the phone-run row: 'a walk with D-pad key events over every row of the screens the plan changes'. In R37, add to Evidence: 'Not checked on a TV, or with a D-pad, as of 2026-12-25.' An automated focus test can come later.
- **6, Palette review** (keep, correct the text, set by owner). Leave ruling 6. Add a dated row: '2026-12-02 · Contrast floor · Text under 24 sp clears 7:1 on every background, icons 3:1 (SPEC R36).' R36 Evidence: cite that row instead of ruling 6. Palette table, warning and success rows: 'for 3:1 on every container'.
- **7, Emoji dropped** (keep, correct the text, set by owner). Keep the ruling, and do not record it as built. In R11's Acceptance, cover code that builds UI text, with a baseline (see R11). Fix the last-finished-file line first, because its symbol is the only sign of what happened: 'Deleted: <file>' and 'Updated: <file>' as fork strings. The rest can wait for the Folders and Devices rework.
- **10, Navigation bar, Status first, rail on TV** (keep, correct the text, set by owner). Leave ruling 10's text and end it with '(SPEC R12)'. If the owner agrees, add a new dated ruling: 'The rail is also used in windows whose width and height are both above compact, such as tablets and unfolded phones.' Phones in landscape keep the bar.
- **14, Backup card on Status only while failing** (change, set by owner). Ruling 14 and R34: 'Status shows a backup card while the last automatic backup failed, or while the 7-day notice of R34 is due.' For the second case use the notification's existing words: 'No backup for 7 days', 'Changes are waiting to be backed up.', with an action that opens Backup and restore. BackupOverdue.due() already decides when it applies. Build it together with the R44 change.
- **18, A fix starts a backup** (change, set by owner). Call the same check when Status resumes and when the service starts, not only on the backup screen. Add "space freed" to ruling 18 and backup R13, retried once when the free space covers a backup. Test each entry point: Status card, notification, onboarding.
- **19, Up to date apart from Change waiting** (change, set by owner). Add a row to R29: 'on, a backup was made but the folder holds none of this phone's backups: "No backup in the folder · a new one is on its way"', and schedule a backup at once when the screen finds this. Say in ruling 19 that 'Up to date' also means the newest backup file is still there. Acceptance: a unit test of the summary builder with a past success and an empty list.
- **32, Upstream sync: fork-owned resources** (keep, correct the text, set by owner). Leave the dated ruling and end it with '(SPEC R41, which says when an upstream resource may be edited)'. Take R41's corrected first sentence from its verdict above.
- **23, Widget button** (change, set by owner). Add to R25: "With no service running, 'Run anyway' and 'Follow rules' on the widget store the choice and start the service, as the shortcuts do (R27)." Route the widget button through the same path as the shortcuts, because Android 12 and later limit starting a foreground service from a background broadcast. Test: receiver called with no service, expect a start request.
- **25, Shortcuts (ruling)** (keep, correct the text, set by owner). Do not rewrite it. Append: "label is 'Follow rules', and the shortcuts follow the stored force choice, not the live state, since 2026-12-03 (SPEC R27)". Today the ruling says "Follow my rules, shown according to the state", which someone reading only this file would build wrongly.

## CLAUDE.md, CONTRIBUTING.md and spec conventions

| Rule | Name | Set by | Built | Verdict |
|---|---|---|---|---|
| file-ownership | CLAUDE.md is fork-only; CONTRIBUTING.md stays as upstream wrote it | builder | built | keep, correct the text |
| pr-required | Every change to main goes through a pull request | builder | built | holds |
| no-force-no-delete | Force pushes and deleting main are blocked | builder | built | holds |
| codeql-gate | Merge blocked on CodeQL error-level or high/critical alerts | builder | built | keep, correct the text |
| build-check | Merge blocked until Build / Build Debug passes; only GitHub Actions runs count; branch need not be current | builder | built | keep, correct the text |
| only-required-check | Build / Build Debug is the only required check, on purpose | builder | built | change |
| sign-needs-secrets | Sign / Sign debug needs secrets that forks and Dependabot do not get | builder | contradicted by code | keep, correct the text |
| analyze-names | Analyze (...) job names change with the language list, so they are not required | builder | built | holds |
| wait-every-check | Wait for every check to pass before merging | builder | process rule | holds |
| github-token-pr | A PR opened with GITHUB_TOKEN starts no other workflow; close and reopen or push to start the build | builder | process rule | keep, correct the text |
| branch-names | Branches are named feat/, fix/, test/ or docs/ | builder | process rule | keep, correct the text |
| gh-repo-flag | Always pass -R, because gh resolves to upstream | builder | process rule | holds |
| commits-follow-contributing | Commits follow CONTRIBUTING.md: conventional, lower case, optional scope | builder | process rule | holds |
| sign-off | Every commit carries a Signed-off-by line matching its author | upstream | process rule | holds |
| spec-citation-form | Code and tests cite a rule with its spec's folder name | owner | built | holds |
| speccheck-behaviour | speccheck asks about an unnamed citation instead of blocking | builder | partly | keep, correct the text |
| owner-approves-merge | The owner approves each merge | owner | process rule | holds |
| merge-command | Merge with --match-head-commit and --delete-branch; the repository does not delete branches itself | builder | built | holds |
| no-releases | No version tags or releases unless the owner asks | owner | built | holds |
| toolbar-duplicate | On a Duplicate resources error for ThemeOverlay.Syncthing.Toolbar, delete only the fork's night style | builder | scope only | holds |
| v23-overrides | values-v23 and values-night-v23 always apply and outrank upstream; on a duplicate keep upstream's and recheck contrast | builder | built | holds |
| v23-orphans | If upstream renames or drops an overridden name, delete the fork's override | builder | process rule | holds |
| squash-default | Squash by default; the body is built from commit messages and keeps the sign-offs | owner | built | holds |
| rebase-merge | Rebase-merge when every commit stands alone, so each stays revertible | owner | process rule | keep, correct the text |
| merge-commit-sync | Merge commits only for upstream syncs; never squash or rebase a sync | owner | process rule | keep, correct the text |
| bump-workflows-never-ran | Upstream's scheduled bump workflows have not run here; GitHub keeps them off in forks | builder | contradicted by code | keep, correct the text |
| bumps-through-syncs | Go, Syncthing and dependency bumps arrive through upstream syncs | builder | not built | change |
| bump-prs-if-enabled | If the bump workflows are turned on, their PRs land like any other | builder | not built | keep, correct the text |
| logs-folder | Command output goes to build-logs/, ignored through .git/info/exclude | owner | built | keep, correct the text |
| issue-tracker | Report bugs in upstream's tracker using a template | upstream | contradicted by code | change |
| no-ai-contributions | No wholly or mostly AI-generated contributions, and no unsolicited PRs from new contributors | upstream | contradicted by code | keep, correct the text |
| line-endings | All text files use Unix line endings | upstream | partly | holds |
| issue-number | Commits that resolve an issue end with (fixes #123) | upstream | process rule | keep, correct the text |
| pr-text-is-commit-message | The pull request title and description become the commit message | upstream | contradicted by code | holds |
| no-rebase-during-review | Add correction commits and merge from main; do not rebase during review | upstream | process rule | holds |
| tests-in-fork | No test strategy yet; keep tests in your fork and avoid test-only dependencies | upstream | contradicted by code | holds |
| translations | Translations go through Weblate | upstream | partly | holds |
| licence | Contributions are under the project's existing licence, MPLv2 | upstream | built | holds |
| kinds | Rule kinds: O owner rule, D decided, I inherited, A assumed, Q open | builder | partly | holds |
| since | Since holds a date, who decided, and how | builder | partly | keep, correct the text |
| history | SPEC-history.md has one line per change and is never a source of current rules | builder | built | holds |
| current-truth | SPEC.md states only what is true now | builder | contradicted by code | keep, correct the text |
| evidence-reachable | Evidence names what was checked and where | builder | partly | change |
| acceptance | Every rule has an Acceptance, collected in a derived list | builder | partly | keep, correct the text |
| merge-methods | Ruleset allows merge, squash and rebase | builder | built | holds |
| fork-pr-safety | Workflows are safe to run on outside pull requests | unknown | built | holds |

### Proposed text

- **file-ownership, CLAUDE.md is fork-only; CONTRIBUTING.md stays as upstream wrote it** (keep, correct the text, set by builder). Add after the first paragraph: 'Here CONTRIBUTING.md applies only to commit messages, sign-off, coding style and licensing. Its issue tracker, contribution policy and test advice are upstream's.' Directing visitors is handled under contributing:issue-tracker.
- **codeql-gate, Merge blocked on CodeQL error-level or high/critical alerts** (keep, correct the text, set by builder). 'a merge is blocked while CodeQL reports an error-level or high/critical-severity alert, while its analysis is still running, or if it is not configured;'
- **build-check, Merge blocked until Build / Build Debug passes; only GitHub Actions runs count; branch need not be current** (keep, correct the text, set by builder). Keep the rule. Add a test to .github/scripts/test_fork_resource_check.py that fails when common-build.yaml no longer contains `testDebugUnitTest` and `lint`, and make `resources` a required check so that this test counts. Until then, add the point to the sync steps.
- **only-required-check, Build / Build Debug is the only required check, on purpose** (change, set by builder). Require `resources` as well, and write: 'Two checks are required: `Build / Build Debug` and `resources`. `resources` rejects edits to upstream's strings.xml and themes.xml unless the branch name starts with `sync/upstream-`, so an early upstream fix that touches them needs such a branch.' The ruleset change is the owner's to make.
- **sign-needs-secrets, Sign / Sign debug needs secrets that forks and Dependabot do not get** (keep, correct the text, set by builder). '`Sign / Sign debug` is not required: it only installs apksigner and signs with a public debug key, so a failure is usually a runner problem.'
- **github-token-pr, A PR opened with GITHUB_TOKEN starts no other workflow; close and reopen or push to start the build** (keep, correct the text, set by builder). 'A PR opened by a workflow with the default `GITHUB_TOKEN` gets runs that wait for approval. Read the diff, then select "Approve workflows to run" in the merge box.' Change the matching sentence at the end of 'Automated pull requests' too.
- **branch-names, Branches are named feat/, fix/, test/ or docs/** (keep, correct the text, set by builder). Keep the four prefixes. Add: 'An upstream sync uses `sync/upstream-YYYY-MM-DD`; the resource check depends on that prefix.'
- **speccheck-behaviour, speccheck asks about an unnamed citation instead of blocking** (keep, correct the text, set by builder). Add: 'speccheck is run by hand before a PR that touches a spec. A BLOCK may be waived when the file cites a part of the rule that did not change; name the file and the reason in the PR. Finished plans are not updated.' Add it to CI only if the owner agrees to publish the script.
- **rebase-merge, Rebase-merge when every commit stands alone, so each stays revertible** (keep, correct the text, set by owner). Keep the rule and add: 'Unrelated fixes go in separate PRs, each squashed. Use one rebase-merged PR only when the commits already stand alone.'
- **merge-commit-sync, Merge commits only for upstream syncs; never squash or rebase a sync** (keep, correct the text, set by owner). Add: 'On the sync branch run `python .github/scripts/fork_resource_check.py --write-baseline`, read what changed in the baseline, and commit it. Then reread upstream's changes to .github, README.md and in-app links, and check that common-build.yaml still runs `testDebugUnitTest`.'
- **bump-workflows-never-ran, Upstream's scheduled bump workflows have not run here; GitHub keeps them off in forks** (keep, correct the text, set by builder). 'Upstream's scheduled workflows start in this fork but do nothing, because each job runs only when the owner is `researchxxl`. If a sync removes that guard, disable the workflow. Dependabot has opened no PR here.'
- **bumps-through-syncs, Go, Syncthing and dependency bumps arrive through upstream syncs** (change, set by builder). 'Bumps normally arrive through upstream syncs. A security fix in Syncthing, Go or a bundled library does not wait for a sync: land it in a `fix/` PR that moves only the submodule and `go_version`.' Ask the owner to confirm 'within 7 days' and 'sync monthly'. First action: Syncthing v2.2.0 (not the v2.2.1 release candidate) and Go 1.27.5.
- **bump-prs-if-enabled, If the bump workflows are turned on, their PRs land like any other** (keep, correct the text, set by builder). Add one sentence to the existing paragraph: 'The submodule workflow also proposes release candidates; do not merge one unless the owner asks.'
- **logs-folder, Command output goes to build-logs/, ignored through .git/info/exclude** (keep, correct the text, set by owner). Add: 'It is scratch space and may be emptied, so specs and plans never cite it. In a new clone, add `build-logs/` to `.git/info/exclude` first.' Where evidence lives is set in spec-convention:evidence-reachable.
- **issue-tracker, Report bugs in upstream's tracker using a template** (change, set by upstream). Leave CONTRIBUTING.md unchanged. Ask the owner to turn on issues and private vulnerability reporting before the first release. Add a fork string for the tracker link in strings_fork.xml (as ui-design R41 requires) and a short fork notice, linked from the repository description, saying where to report.
- **no-ai-contributions, No wholly or mostly AI-generated contributions, and no unsolicited PRs from new contributors** (keep, correct the text, set by upstream). Add to the scope sentence in CLAUDE.md: 'This fork is written with AI assistance and says so in each commit. Upstream refuses AI-written pull requests, issues and comments, so never post any there.'
- **issue-number, Commits that resolve an issue end with (fixes #123)** (keep, correct the text, set by upstream). In CLAUDE.md: 'Name an upstream issue in full, `researchxxl/syncthing-android#350`. A bare `#n` means this fork's own number.' Apply it to new text and to rules being edited anyway; no separate clean-up is needed.
- **since, Since holds a date, who decided, and how** (keep, correct the text, set by builder). Leave the 34 lines alone. From now on: 'Since: date · who · own words, agreed rewording or migrated. What changed goes in SPEC-history.md.' Add that line to the spec headers so the rule can be found.
- **current-truth, SPEC.md states only what is true now** (keep, correct the text, set by builder). Rewrite the run-conditions introduction and R05's evidence now. In ui-design replace 'Today' with 'Before this spec (71fca13c)' whenever a rule is next edited. New code references use a method name, or file:line@commit.
- **evidence-reachable, Evidence names what was checked and where** (change, set by builder). 'Evidence cites only what is in this repository, on GitHub or otherwise public. A measurement is written out in the field. No device serial numbers; name the model.' Commit raw files only when the numbers alone are not enough.
- **acceptance, Every rule has an Acceptance, collected in a derived list** (keep, correct the text, set by builder). Add to the convention: 'If an acceptance has not been run, Evidence says "Not run:" and why.' Mark R36's 320 dp and 200% text check and R37's TV check that way. In R10 replace `dk audit` with the resource check; in R36 replace it with the contrast unit tests.
