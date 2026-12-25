# Automatic config backup spec

Scope: the app writes backups of its configuration by itself, keeps a bounded number of them, and lets the user restore one, in the haziaferi/syncthing-fork-fork build of Syncthing-Fork.

History: `SPEC-history.md`, one line per change. It is never a source of current rules.

Kinds: O owner rule · D decided · I inherited · A assumed · Q open.

## Rule index

| ID | Name | Section |
|---|---|---|
| D-R01 | Jobs and how often | 1. Purpose and jobs |
| D-R02 | Feature in scope, interface by discussion | 1. Purpose and jobs |
| D-R03 | Included files | 2. The archive |
| D-R04 | Same layout as the manual export | 2. The archive |
| D-R05 | Encryption of the private key | 2. The archive |
| D-R06 | Settings file format | 2. The archive |
| D-R07 | Backing up while Syncthing runs | 2. The archive |
| I-R08 | Atomic config writes | 2. The archive |
| D-R09 | Backup folder | 3. Storage |
| D-R10 | Writing and checking a backup | 3. Storage |
| D-R11 | Retention | 3. Storage |
| D-R12 | File names | 3. Storage |
| D-R13 | Trigger | 4. When a backup runs |
| D-R22 | Runtime preference keys | 4. When a backup runs |
| D-R14 | No backup during import or export | 4. When a backup runs |
| D-R15 | Off by default | 4. When a backup runs |
| D-R16 | Feature settings and status | 5. Status and restore |
| D-R17 | Settings and restore controls | 5. Status and restore |
| D-R19 | Password removed or changed | 6. Edge cases |
| D-R18 | Test plan | 7. Test plan |
| D-R20 | Off-device upload | Out of scope |
| D-R21 | Backing up synced data | Out of scope |

## Glossary

| Term | Meaning |
|---|---|
| automatic backup | an archive the app writes without the user asking, under the rules of this spec |
| manual export | the archive written by "Export configuration" in the Backup and restore screen, `SyncthingService.exportConfigResult()` |
| backup folder | the folder automatic backups are written to, relative to shared storage |
| backup password | the value of `Constants.PREF_BACKUP_PASSWORD`, shared by manual export, import and automatic backups |
| included files | the files an automatic backup holds, listed in R03 |
| content hash | a SHA-256 over the included files' names and bytes in a fixed order, with the app settings taken without the runtime keys of R22 |
| shared storage | `Environment.getExternalStorageDirectory()`, usually `/storage/emulated/0` |

## 1. Purpose and jobs

A phone that is lost, reset or replaced takes its Syncthing configuration with it: the device ID, the folder and device list, and the app's own settings. Before this feature the only protection was "Export Configuration", which the user had to remember to press, so the newest export was often weeks old. Upstream users asked for unattended backups in researchxxl/syncthing-android#240 and #413; upstream closed both and asked for a pull request ("pr pls").

### D-R01 · Jobs and how often

**Rule:** The feature serves the jobs below, for the users and as often as each row says.

**Values:**

| Job | Who | How often | Done when |
|---|---|---|---|
| As a user, I always have a recent backup of my configuration without thinking about it | every user who turns the feature on | continuously, after each configuration change | the newest automatic backup holds the configuration as it was at most one debounce period ago |
| As a user moving to a new phone, I restore my configuration from a backup that left the old phone through my own sync or copy | a user replacing or resetting a phone | once per phone change | the new install shows the old device ID, folders and devices |
| As a user who made a bad change, I go back to an earlier configuration | a user who broke a setting | rarely | the chosen backup is imported and Syncthing runs on it |

**Evidence:** researchxxl/syncthing-android#240 (daily, weekly or monthly export, mirrored to a PC by Syncthing) and #413 (periodic export, user-chosen destination); read 2026-11-23.

**Acceptance:** none: the jobs are checked through R03 to R18.

**Since:** 2026-11-23 · builder · own words

### D-R02 · Feature in scope, interface by discussion

**Rule:** Automatic config backup is built in this fork. Its behaviour is settled in R17. The layout and wording of its controls are settled with the owner in a design pass over the whole app's interface, done with the design skills, before the screen is built.

**Why:** The owner wants the backup controls designed together with the rest of the app's UI, not on their own.

**Acceptance:** none: a scope and working-practice decision.

**Since:** 2026-11-24 · owner · agreed rewording

## 2. The archive

### D-R03 · Included files

**Rule:** An automatic backup holds the files in the table below, and nothing else. Most notably, it never holds the index database.

**Why:** The index describes files on this phone. Restored onto a reset phone, it puts every folder into an error state (researchxxl/syncthing-android#210). It is also the largest item by far, and copying it consistently would mean stopping Syncthing.

**Values:**

| File | In the archive as | When |
|---|---|---|
| `config.xml` | `config.xml` | always |
| `cert.pem` | `cert.pem` | always |
| `key.pem` | `key.pem` | always |
| `https-cert.pem`, `https-key.pem` | the same names | both present on the device, else neither |
| app settings | `Constants.getSharedPrefsFile()` name | always, written by `ConfigArchive.writePrefs` |
| `index-v2/` | not included | never |

**Evidence:** `SyncthingService.exportConfigGated()` lists the manual export's files, `index-v2` included. `ConfigImporter.stage()` treats the index as optional on import. Read 2026-12-25.

**Acceptance:** A unit test opens a fresh automatic backup and finds exactly the entries of this table for a device with and without the HTTPS pair, and no `index-v2/` entry.

**Not:** Including the index, as the manual export does: see Why.

**Since:** 2026-11-23 · builder · own words

### D-R04 · Same layout as the manual export

**Rule:** An automatic backup is a zip with the manual export's entry names and encryption. The existing import accepts it unchanged.

**Why:** One import path serves both, and the all-or-nothing import (merged 2026-11-23, `b32d7772`) already validates and rolls back.

**Acceptance:** A unit test passes a fresh automatic backup to `ConfigImporter.stage()` with the backup password and gets a `Staged` result, with no `ImportException` thrown.

**Since:** 2026-11-23 · builder · own words

### D-R05 · Encryption of the private key

**Rule:** Automatic backups can only be turned on while a backup password is set, and every automatic backup is AES-256 encrypted with it through `ConfigArchive.writeZip`. No Android Keystore entry is added for the password.

**Why:** An unencrypted backup in shared storage lets any app with storage access, or anyone holding a synced copy, take the device's identity. The password already sits in the app's private settings beside `key.pem` itself, so the Keystore would protect nothing that is not already exposed once that storage is read.

**Acceptance:** A unit test opens a fresh automatic backup without the password and fails, and opens it with the password and succeeds. Turning the feature on with no password set is refused.

**Not:** Unencrypted automatic backups: see Why.

**Since:** 2026-11-23 · owner · agreed rewording

### D-R06 · Settings file format

**Rule:** The app-settings entry is written with allow-listed Java serialization (`ConfigArchive.writePrefs`), the format the manual export writes and the import reads through `AllowListObjectInputStream`.

**Why:** One format keeps manual and automatic archives identical, and the allow-list has already closed the deserialization risk.

**Acceptance:** Covered by R04's test: the import reads the settings entry of a fresh automatic backup.

**Not:** JSON inside this feature: it would give the two kinds of archive different contents. A move to JSON is a separate change for both kinds together, and must still read the old format.

**Since:** 2026-11-23 · owner · agreed rewording

### D-R07 · Backing up while Syncthing runs

**Rule:** An automatic backup never stops, pauses or restarts Syncthing. It reads the included files while Syncthing runs, then checks the archive it wrote (R10) before keeping it.

**Why:** The manual export stops Syncthing for its whole run. A backup after every change must not interrupt syncing.

**Evidence:** `SyncthingService.exportConfigGated()` shuts Syncthing down before it writes the archive.

**Acceptance:** A device test changes a folder setting with Syncthing running. The automatic backup that follows leaves the service state `ACTIVE` throughout, as the service's state log shows.

**Not:** Reusing `exportConfig()` as it is: it stops Syncthing and includes the index.

**Since:** 2026-11-23 · builder · own words

### I-R08 · Atomic config writes

**Rule:** Syncthing and `ConfigXml.saveChanges()` both replace `config.xml` by writing a temporary file and renaming it. So a reader sees either the old or the new file, never a mix.

**Evidence:** Syncthing v2.1.7 (submodule `d6d0181f`) saves through `osutil.CreateAtomic` (`lib/config/wrapper.go:508`), which writes a temporary file, syncs it and renames it over `config.xml` (`lib/osutil/atomic.go:78-126`). `ConfigXml.saveChanges()` does the same since `c58699b9`. Checked 2026-11-23.

**Acceptance:** none: inherited behaviour of the Syncthing binary and the app; R10's check catches a torn copy if a later version changes it.

**Since:** 2026-11-24 · builder · own words

## 3. Storage

### D-R09 · Backup folder

**Rule:** Automatic backups are written to `backups/syncthing/auto/` in shared storage, beside the manual export's default `backups/syncthing/config.zip`. The user can change it in settings as a path relative to shared storage, the way the manual export path works. A missing folder is created; a folder that cannot be written is a failure (R13).

**Why:** The folder survives an uninstall and a data wipe, the very events backups exist for, and the user can add it to a Syncthing folder to send backups off the phone (the pattern in researchxxl/syncthing-android#240). Other apps with storage access can read it, which is why R05 encrypts every backup.

**Acceptance:** A unit test with the default setting writes the backup under `backups/syncthing/auto/`, and with a changed setting under the new folder.

**Not:** App-private storage: it is deleted with the app's data. A folder picker (Storage Access Framework): the app already holds all-files access for syncing.

**Since:** 2026-11-23 · owner · agreed rewording

### D-R10 · Writing and checking a backup

**Rule:** A backup goes through the steps below in order, and stops at the first that fails. A file named `*.zip` in the backup folder is always a complete, checked backup.

**Values:**

| Step | Action | On failure |
|---|---|---|
| 1 | write the archive to `config-auto-<tag>-<stamp>.zip.tmp` in the backup folder | delete the `.tmp` file, record a failure (R13) |
| 2 | run `ConfigArchive.check` on it with the backup password, and parse its `config.xml` | delete the `.tmp` file, record a failure (R13) |
| 3 | rename the `.tmp` file to `config-auto-<tag>-<stamp>.zip` | delete the `.tmp` file, record a failure (R13) |
| 4 | apply retention (R11) | keep the new backup, record a failure (R13) |

**Acceptance:** Unit tests make step 2 fail (a truncated archive, a malformed `config.xml`). Each time, no new `.zip` appears and the existing backups are unchanged.

**Since:** 2026-12-08 · owner · device tag in the name

### D-R11 · Retention

**Rule:** Each phone keeps its own newest 5 automatic backups, those named with its device tag (R12). Pruning runs only after a new backup passes R10, deletes that phone's oldest backups beyond 5 and its own or untagged `.zip.tmp` files older than one day, and never touches any other file: another phone's backups, untagged backups and other files are deleted only by hand.

**Why:** Too few backups lose the chance to go back before a bad change that was itself backed up. Too many fill a folder that Syncthing may also be syncing. Five backups take a few hundred KB. When several phones sync one backup folder, a shared count would let one phone's backups push out another's.

**Acceptance:** A unit test with 6 backups of this phone, 6 untagged backups, 6 of another phone, day-old `.tmp` files of all three kinds and a manual `config.zip` in the folder writes a new backup. 5 of this phone's backups remain, its oldest two are gone, every untagged and other-phone backup is kept, this phone's and the untagged `.tmp` files are gone, the other phone's `.tmp` file and `config.zip` are untouched. A failed backup deletes nothing.

**Not:** A user setting for the count: no request asked for one. Deleting untagged backups, which earlier versions wrote: they may be another phone's.

**Since:** 2026-12-08 · owner · each phone keeps its own 5; untagged backups are kept and deleted by hand

### D-R12 · File names

**Rule:** An automatic backup is named `config-auto-<tag>-<stamp>.zip`: `<tag>` is the device tag, the first 7 characters of the phone's Syncthing device ID read from `cert.pem`, and `<stamp>` is the UTC time the backup started, as `yyyyMMdd'T'HHmmss'Z'`, or the phone's own newest backup's stamp if the clock reads earlier; if that name exists, `-2`, `-3` and so on are added before `.zip`. Untagged names, `config-auto-<stamp>.zip` from earlier versions, are still backups: listed and restored like any other. Retention and the restore list order backups by the parsed stamp, then by that number, never by the raw file name.

**Why:** Local time repeats an hour when daylight saving ends, and the wall clock itself can be set back by hand or by a time correction: a backup named by either could then sort as older than the one before it, and retention would delete the newest backup. UTC removes the first case, and never naming a backup earlier than the newest removes the second. The raw name sorts `-2` before the unsuffixed name (`-` sorts before `.`), so it is not the order. The `config-auto-` prefix keeps automatic backups apart from manual exports. The tag lets each phone tell its own backups apart in a folder several phones sync (R11). It is the short ID Syncthing's web GUI shows, so the user can tell whose a backup is, and a phone restored from a backup takes the old phone's ID and so its tag. The tag never limits where a backup can be restored.

**Acceptance:** Unit tests: the tag of a fixed certificate equals its device ID's first 7 characters, worked out apart from the app; the name for a fixed clock; a second backup in the same second gets `-2` and orders after the first; with the clock set back an hour, the new backup still orders newest and survives retention; untagged and other phones' names are listed and parsed.

**Not:** Local time in the name: see Why. The restore list shows the stamp in local time. The phone's model name as the tag: two phones of one model would share it.

**Since:** 2026-12-08 · owner · device tag in the name

## 4. When a backup runs

### D-R13 · Trigger

**Rule:** A backup runs 10 minutes after the last change, but no later than 60 minutes after the first change it has not yet covered, through a one-off `JobScheduler` job that each change schedules again within that limit. It is skipped when the content hash equals `auto_backup_last_hash` and the backup folder still holds at least one automatic backup of this phone (R12). A failure records its time and reason (R16) and leaves the existing backups untouched.

**Why:** A change trigger keeps the newest backup current without writing identical copies every day, and needs no interval setting. The 10-minute wait turns a burst of edits into one backup. The 60-minute limit stops a steady stream of changes from pushing the backup back forever. The app already schedules work with `JobScheduler` (`JobUtils.java`).

**Values:**

| Event | Counts as a change |
|---|---|
| `ConfigSaved` event from Syncthing (`EventProcessor`) | yes |
| `ConfigXml.saveChanges()` while Syncthing is stopped | yes |
| a shared-preferences change | yes, except the runtime keys of R22 |
| returning from a fix (storage access granted, backup folder changed, password set), feature on | yes, the job is scheduled with no delay |
| a failure, from the table below | no |

| Failure | Recorded reason |
|---|---|
| backup folder missing and not creatable, or read-only | folder not writable |
| storage permission missing | no storage access |
| out of space while writing | out of space |
| R10's check fails | backup failed its check |
| old backups cannot be deleted (R10 step 4) | old backups could not be removed |

**Acceptance:** Unit tests: three changes within 10 minutes schedule one job; a change every 5 minutes still runs the job within 60 minutes of the first; a run with an unchanged hash writes nothing, unless the folder holds only other phones' backups; each failure row records its reason and leaves the existing backups as they were; with a "no storage access" failure recorded and access granted, returning to the screen schedules the job with no delay.

**Not:** A daily, weekly or monthly interval, as researchxxl/syncthing-android#240 and #413 asked: it leaves up to a full period of changes unprotected and writes identical copies. Backing up inside `ConfigXml.saveChanges()` itself: it runs on the caller's thread, often the UI.

**Since:** 2026-12-08 · owner · the skip needs a backup of this phone

### D-R22 · Runtime preference keys

**Rule:** The keys below are written by the app while it runs, not by the user. A change to one never counts as a change (R13), and the content hash leaves them out. They are still written into the backup, as the manual export writes them.

**Why:** Without this list the trigger never settles: `last_sync_id` is written after every batch of Syncthing events, so each would push the job back and change the hash, and the skip-unchanged check would never skip.

**Values:**

| Key | Constant | Written by |
|---|---|---|
| `last_sync_id` | `PREF_EVENT_PROCESSOR_LAST_SYNC_ID` | `EventProcessor`, after each event batch |
| `last_run_time` | `PREF_LAST_RUN_TIME` | `RunConditionMonitor` |
| `app_start_counter` | `PREF_APP_START_COUNTER` | `RestApi` |
| `device_lastseen_` + device ID | `PREF_CACHE_DEVICE_LASTSEEN_PREFIX` | `RestApi` |
| `debug_facilities_available` | `PREF_DEBUG_FACILITIES_AVAILABLE` | `RestApi` |
| `lastBinaryVersion` | `PREF_LAST_BINARY_VERSION` | `RestApi` |
| `btnStateForceStartStop` | `PREF_BTNSTATE_FORCE_START_STOP` | `StateButtons`, `AppConfigReceiver` |
| `previously_selected_syncthing_folder` | `ShareActivity.PREF_PREVIOUSLY_SELECTED_SYNCTHING_FOLDER` | `ShareActivity`, the share screen's last folder |
| `saved_sub_directory_` + folder ID | `ShareActivity.PREF_FOLDER_SAVED_SUBDIRECTORY` | `ShareActivity`, the share screen's last subfolder |
| the status keys of R16 | `auto_backup_last_*`, `manual_export_last_*` | the backup job and the manual export |

**Evidence:** Found by searching `app/src/main/java` for `.edit()` outside the settings screens, 2026-11-23. A key added later that the app writes while running must join this table.

**Acceptance:** A unit test writes each key in the table and finds no job scheduled and the content hash unchanged; writing a user setting such as `PREF_RUN_ON_WIFI` schedules the job.

**Since:** 2026-12-01 · owner · backup screen controls

### D-R14 · No backup during import or export

**Rule:** No automatic backup runs while an import, a pending rollback (`ConfigImporter.isRollbackPending()`) or a manual export is in progress. A job that finds one of these reschedules itself for 10 minutes later.

**Why:** A backup taken mid-import could capture a half-restored configuration and then prune a good backup in its favour.

**Acceptance:** A unit test with a pending rollback marker runs the backup job. It writes no file and schedules itself again.

**Since:** 2026-11-23 · builder · own words

### D-R15 · Off by default

**Rule:** The feature is off on a new install and stays off after an update. The user turns it on in Backup and restore, which first asks for a backup password if none is set (R05).

**Why:** It needs a password nobody has set yet, and it writes files to shared storage that the user did not ask for.

**Acceptance:** A unit test reads `auto_backup_enabled` on fresh preferences and gets false; no job is scheduled until it is turned on.

**Not:** On by default: it would protect users who never open the settings, but it would write unencrypted or unasked-for files.

**Since:** 2026-12-01 · owner · backup screen controls

## 5. Status and restore

### D-R16 · Feature settings and status

**Rule:** The feature keeps the settings below in the app's shared preferences. A backup excludes the keys marked as status, and an import never overwrites them, as it already does for the backup path and password (`ConfigArchive.applyPrefs()`).

**Values:**

| Key | Holds | Kind |
|---|---|---|
| `auto_backup_enabled` | on or off (R15) | setting |
| `auto_backup_rel_folder` | the backup folder (R09) | setting |
| `auto_backup_last_success` | time of the last good backup | status |
| `auto_backup_last_failure` | time and reason of the last failure | status |
| `auto_backup_last_hash` | content hash of the newest backup | status |
| `manual_export_last_success` | time of the last good manual export | status |
| `manual_export_last_failure` | time and reason of the last failed manual export or restore from the export file | status |

**Acceptance:** A unit test imports an archive whose settings hold the status keys, and the device's own status values are unchanged.

**Since:** 2026-12-01 · owner · backup screen controls

### D-R17 · Settings and restore controls

**Rule:** The app offers the controls below and they behave as each row says. Where they sit and how they are worded come from the design pass (R02).

**Why:** Without these controls, restoring meant copying a backup onto the manual export path, or pointing that path at the backup, by hand.

**Values:**

| Control | Behaviour |
|---|---|
| switch | turns the feature on or off (R15); with no backup password set, a tap opens the password dialog, and the switch turns on only once a password is saved there |
| turning off | stops new backups only; existing backups stay in the folder and in the restore list, with no prompt |
| backup folder | a typed path relative to shared storage, like the manual export's path (R09) |
| status | the switch's summary follows the ui-design spec, rule "Automatic backup status" ("Up to date" or "Change waiting" with the last backup's date and time) |
| restore from export file | restores the manual export through the same confirmation and password rules as a backup |
| failure tap | opens the fix: no storage access opens the permission screen, an unwritable folder opens the folder editor, a removed password opens the password dialog; any other reason opens the log |
| restore | available whether Syncthing runs or not, and whether the feature is on or off. A running Syncthing is stopped for the swap (a starting one is waited for, up to 60 seconds, else nothing changes), and afterwards Syncthing starts if the run conditions allow and the app was not exited; the restore list and the export file both follow this. It lists the backups in the backup folder newest first and imports the chosen one through the all-or-nothing import |
| restore password | when no password is set or the set one does not open the backup, a dialog asks for that backup's password; if the restore works and no password was set before, the entered one becomes the backup password. An unencrypted export file restores without a password while none is set; while one is set it is refused, since every export made with it is encrypted and an unencrypted one may have been put there by another app. An unencrypted automatic backup is refused. "Encrypted" means every file in the archive is AES-encrypted: an archive with only some files encrypted is refused always, as the app never writes one (it may be the user's encrypted keys copied beside a config.xml someone else wrote). The restore checks and extracts a private copy of the archive in the app's cache, so a file replaced in shared storage after the checks is never extracted. |
| restored on or off | the backup's own `auto_backup_enabled` is restored like any other setting (R16) |
| notification | shown only while the feature is on and a change is waiting and the last good backup (or, if there was none, the first waiting change) is 7 days old or more, and the waiting change is also older than the job's longest wait (60 minutes, `AutoBackupScheduler.MAX_WAIT_MS`), so a change the job still covers raises nothing; gives the current failure's reason as a sentence, or "Changes are waiting to be backed up." when no failure is current; opens the backup settings on tap, and goes away after the next good backup |

**Acceptance:** On the device run (R18): turn the feature on with no password set and see the password dialog; see the status update after a change; restore the second-newest backup from the list onto a cleared debug install, entering its password when asked. With Syncthing stopped by its run conditions, restore a backup and see Syncthing stay stopped; with them met, see it start after the restore.

**Not:** A system folder picker: writing through document URIs would rework the writer, retention and the restore list (R09 to R12). A "Back up now" control: backups follow changes (R13), and the manual export covers an on-demand copy. Asking to delete backups when turning off: it risks deleting the only copy. Relative times such as "2 hours ago": they do not match the dated names in the restore list.

**Since:** 2026-12-08 · owner · restore is available while Syncthing is stopped

## 6. Edge cases

### D-R19 · Password removed or changed

**Rule:** If the backup password is cleared while the feature is on, the feature turns itself off and records the reason as a failure. If the password changes, new backups use the new password, and older backups keep the old one.

**Acceptance:** Unit tests clear the password (the feature is off, and the failure reason names the password) and change it (the next backup opens only with the new password).

**Since:** 2026-11-23 · builder · own words

## 7. Test plan

### D-R18 · Test plan

**Rule:** Each level below passes before the feature's pull request is merged.

**Values:**

| Level | Covers | Rules | Runs |
|---|---|---|---|
| Unit (Robolectric) | contents, layout, encryption, folder, write-check-rename, names, retention, trigger, skip-unchanged, runtime keys, off by default, import exclusion, password changes | R03 R04 R05 R09 R10 R11 R12 R13 R14 R15 R16 R19 R22 | every commit, in CI's `testDebugUnitTest` |
| Device (`.debug` build on the owner's phone, release untouched) | backup while syncing, restore onto a cleared debug install | R07 R17 | once before merge |

**Acceptance:** CI's Build / Build Debug check passes on the pull request, and the device run is logged in the plan's progress section.

**Since:** 2026-11-23 · builder · own words

## Acceptance list

- R03 · Included files: A unit test opens a fresh automatic backup and finds exactly the entries of this table for a device with and without the HTTPS pair, and no `index-v2/` entry.
- R04 · Same layout as the manual export: A unit test passes a fresh automatic backup to `ConfigImporter.stage()` with the backup password and gets a `Staged` result, with no `ImportException` thrown.
- R05 · Encryption of the private key: A unit test opens a fresh automatic backup without the password and fails, and opens it with the password and succeeds. Turning the feature on with no password set is refused.
- R06 · Settings file format: Covered by R04's test: the import reads the settings entry of a fresh automatic backup.
- R07 · Backing up while Syncthing runs: A device test changes a folder setting with Syncthing running. The automatic backup that follows leaves the service state `ACTIVE` throughout, as the service's state log shows.
- R09 · Backup folder: A unit test with the default setting writes the backup under `backups/syncthing/auto/`, and with a changed setting under the new folder.
- R10 · Writing and checking a backup: Unit tests make step 2 fail (a truncated archive, a malformed `config.xml`). Each time, no new `.zip` appears and the existing backups are unchanged.
- R11 · Retention: A unit test with 6 backups of this phone, 6 untagged backups, 6 of another phone, day-old `.tmp` files of all three kinds and a manual `config.zip` in the folder writes a new backup. 5 of this phone's backups remain, its oldest two are gone, every untagged and other-phone backup is kept, this phone's and the untagged `.tmp` files are gone, the other phone's `.tmp` file and `config.zip` are untouched. A failed backup deletes nothing.
- R12 · File names: Unit tests: the tag of a fixed certificate equals its device ID's first 7 characters, worked out apart from the app; the name for a fixed clock; a second backup in the same second gets `-2` and orders after the first; with the clock set back an hour, the new backup still orders newest and survives retention; untagged and other phones' names are listed and parsed.
- R13 · Trigger: Unit tests: three changes within 10 minutes schedule one job; a change every 5 minutes still runs the job within 60 minutes of the first; a run with an unchanged hash writes nothing, unless the folder holds only other phones' backups; each failure row records its reason and leaves the existing backups as they were; with a "no storage access" failure recorded and access granted, returning to the screen schedules the job with no delay.
- R22 · Runtime preference keys: A unit test writes each key in the table and finds no job scheduled and the content hash unchanged; writing a user setting such as `PREF_RUN_ON_WIFI` schedules the job.
- R14 · No backup during import or export: A unit test with a pending rollback marker runs the backup job. It writes no file and schedules itself again.
- R15 · Off by default: A unit test reads `auto_backup_enabled` on fresh preferences and gets false; no job is scheduled until it is turned on.
- R16 · Feature settings and status: A unit test imports an archive whose settings hold the status keys, and the device's own status values are unchanged.
- R17 · Settings and restore controls: On the device run (R18): turn the feature on with no password set and see the password dialog; see the status update after a change; restore the second-newest backup from the list onto a cleared debug install, entering its password when asked. With Syncthing stopped by its run conditions, restore a backup and see Syncthing stay stopped; with them met, see it start after the restore.
- R19 · Password removed or changed: Unit tests clear the password (the feature is off, and the failure reason names the password) and change it (the next backup opens only with the new password).
- R18 · Test plan: CI's Build / Build Debug check passes on the pull request, and the device run is logged in the plan's progress section.

## Out of scope

### D-R20 · Off-device upload

**Rule:** The app does not upload backups anywhere. Getting them off the phone is left to the user, for example by syncing the backup folder with Syncthing itself.

**Why:** Cloud accounts and a network uploader do not belong in a sync app that already moves files between the user's own devices.

**Acceptance:** none: a scope boundary.

**Since:** 2026-11-23 · builder · own words

### D-R21 · Backing up synced data

**Rule:** Automatic backups cover the configuration only, never the files in synced folders or the index database.

**Why:** Synced data is recovered from the other devices. The index is excluded by R03.

**Acceptance:** none: a scope boundary, checked through R03's test.

**Since:** 2026-11-23 · builder · own words
