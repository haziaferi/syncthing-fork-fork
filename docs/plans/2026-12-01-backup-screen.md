# Backup and restore screen: implementation plan

**Goal:** the automatic backup built in PR #6 gets its controls. "Import and Export" becomes "Backup and restore": a switch with an honest status, a failure row with its fix, the password dialog, a restore list for automatic backups, and export or restore results that stay on screen. The Settings root gets its new order and a summary on every entry.
**Approach:**
- Every word, state, order and action mapping lives in small fork-owned Kotlin functions with unit tests (owner, 2026-12-01).
- The Compose screens only draw what those functions return. The drawn screens and a TalkBack walk are checked on the owner's phones with the CI debug build.
- The backup engine (`backup/`) is reused; it gains the manual-export status keys and a "back up now after a fix" trigger.
- `SyncthingService` gains export and restore calls that say why they failed, instead of true or false.
- New code goes in the fork-owned package `com.nutomic.syncthingandroid.backup.ui`; the screens go in `settings/backup/`.
**Stack:** Kotlin and Java (minSdk 23, compileSdk 37); Compose material3 1.4.0 with `me.zhanghai.compose.preference`; Navigation3 (`SettingsNavigation.kt`); JUnit 4, Robolectric 4.18.1 (`sdk = 37`), Truth.
**Spec:** `docs/specs/ui-design/SPEC.md` rules R15, R28, R29, R30, R31, R32, R33, R35 (and R17, R18, R36, R41 for wording and floors); `docs/specs/auto-config-backup/SPEC.md` rules R13, R15, R16, R17, R22. R34 (Status fault card, notification) is step 4.
**Carry out with:** `dev-engineering-suite:plan-runner`; tick each step as it is done.

## Applies to every task

- **Branch and worktree:** `feat/backup-screen`, cut from `origin/main` at `abe4e7ac`, in the worktree `build-logs/wt-backup-screen`. The plan file stays in the main checkout, uncommitted.
- **Gradle:** from the worktree root in Git Bash, with `export IS_COPILOT=true ANDROID_HOME="$(cygpath -w "$LOCALAPPDATA/Android/Sdk")"`:
  - run it as `cmd //c "start /belownormal /b /wait gradlew.bat --no-daemon <tasks>" > ../<name>.log 2>&1`;
  - one build of this project at a time; other projects' daemons may be running, which is fine;
  - read results from `app/build/test-results/testDebugUnitTest/*.xml`, not the console.
- **Commits:** conventional, lower case, scope `backup` (or `settings`, `docs`), `git commit -s`, ending with the `Co-Authored-By` line the session gives. LF line endings only: check `git ls-files --eol <files>` shows `i/lf` before each commit.
- **R41, fork-owned files:**
  - New strings go only in `res/values/strings_fork.xml` and `res/values-it/strings_fork.xml`, with the text in the String table below.
  - Every key added to the English file gets its Italian line in the same commit. `ForkStringsItalianTest.italian_hasEveryForkKey` fails otherwise.
  - Upstream files change only where a task names them: `SyncthingService.java`, `SettingsRootScreen.kt`, `SettingsNavigation.kt`, `ConfigArchive.java` (only if Task 3 needs it).
  - `res/values*/strings.xml` and upstream themes are not edited. `SettingsImportExportScreen.kt` stays in the tree, unused.
- **Wording:** R17 and R18 apply (sentence case, no "please", "tap", "click", "!", ALL CAPS, emoji, arrows; "Wi-Fi", "Web GUI"). Apostrophes are escaped as `\'`. The resource check enforces this in both string files.
- **Dates:** the date and time on screen use `java.text.DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)` and `getDateInstance(DateFormat.MEDIUM, locale)`, in the phone's locale and time zone (R29). Tests fix `Locale.UK` and `TimeZone` "UTC" and expect, for example, "25 Nov 2026, 14:02".
- **Tests:**
  - Kotlin, Robolectric, with `@RunWith(RobolectricTestRunner::class)` and `@Config(application = android.app.Application::class, sdk = [37])`.
  - Name tests `<what>_<expected>`, with `// SPEC:ui-design:Rnn` or `// SPEC:auto-config-backup:Rnn` above every test that proves a rule.
  - Reuse the helpers in `app/src/test/java/com/nutomic/syncthingandroid/backup/` (fake clock, temp folders) by copying what is private.
- **Storage access:** `PermissionUtil.haveStoragePermission(context)` is the one check. The permission screen is the intent `PermissionUtil` or onboarding already uses for all-files access; reuse it.

## Already failing before this plan

No tests were failing. On `main` at `abe4e7ac`, `:app:testDebugUnitTest :app:lintDebug` gave 274 tests, 7 skipped (the symbolic-link tests this host cannot run), 0 failures, and lint 0 errors / 5 warnings (the step 2 branch's last run plus PR #13's tests, 2026-11-28).

## Decisions taken with the owner (2026-12-01)

- **R15 in full now:** all eight Settings root entries in the new order, each with a summary (drafted in the String table; the owner reviews them in this plan).
- **Export memory:** two saved status keys, `manual_export_last_success` and `manual_export_last_failure`, kept like the automatic backup's status keys. They are left out of backups, never overwritten by an import, and not counted as a change. Backup spec R16 and R22 gain them (Task 1).
- **Checking the screens:** logic tests plus the phones; no Compose UI test dependency.
- **Restore without Syncthing running:** both restore rows stay visible, disabled, with the summary "Available while Syncthing runs".
- **Italian:** drafted here for review, as in step 2.

## Cases to watch

- **Failure older than the last success:** an old failure must not show a failure row. "Failing" means the failure's time is later than the last success (Task 2).
- **Failing with no backup ever:** the switch summary reads "No backup yet", with no promise about the next change, and not a "Last backup" with no date (Task 2).
- **Right after turning the switch on:** a backup is already queued, so the summary reads "No backup yet · the first is on its way" (Task 2).
- **Password removed while off:** the "Automatic backup is off: no password" row still shows, because the feature turned itself off (Task 2).
- **Backup folder with no automatic backups but other files** (a manual `config.zip`, a `.tmp`): the restore list is empty and shows the empty state; only `config-auto-*.zip` count (Task 5).
- **The set password does not open an older backup** (password changed since): the confirmation shows the password field. With no password set, the field shows with its helper line (Task 5).
- **Wrong password on restore:** the result is "Restore failed: wrong password"; the field stays open and nothing changes (Tasks 4, 8).
- **Export to a folder that cannot be created:** "Export failed: can't write to the folder", kept on the row after a restart (Tasks 3, 4).
- **Returning from the permission screen with access granted:** a backup is scheduled at once only when the feature is on and the recorded failure was "no storage access" (Task 6).
- **Switch turned on from the password dialog:** "Save" sets the password and turns the feature on in one go. Cancel leaves both unchanged (Task 7).
- **Long paths at 320 dp and 200% text** (R19): paths wrap at "/"; checked on the phones (Task 11).
- **Italian short texts:** no length limit here, but the key-parity and placeholder checks apply (Tasks 2 to 10).

## Questions for you

None open. The owner confirmed the plan for v1 on 2026-12-01, including the String table, the root summaries, the Italian and the choices where the spec is silent, on condition that it holds no contradictions and suits real use. A check that day fixed five points:
- a failed restore from the export file now shows on its own row, not as "Export failed";
- a missing export file reads "Restore failed. Nothing changed.", not a folder error;
- setting a password from the "no password" failure row turns automatic backup back on;
- two status lines no longer promise a backup on "your next change" when one is already queued or backups are failing (R29, two new rows);
- "Restore from export file" uses the restore list's confirmation.

## String table

Keys are added by the task named in the last column, English and Italian together. `%1$s` and `%2$s` are dates or paths; `%1$d` is a count.

| Key | English | Italian | Task |
|---|---|---|---|
| fork_settings_run_conditions_summary | When Syncthing runs: networks, power and schedule | Quando eseguire Syncthing: reti, alimentazione e pianificazione | 10 |
| fork_settings_backup_title | Backup and restore | Backup e ripristino | 9 |
| fork_settings_backup_summary | Automatic backup, password and restore | Backup automatico, password e ripristino | 10 |
| fork_settings_ui_summary | Theme, density and colours | Tema, densità e colori | 10 |
| fork_settings_behaviour_summary | Start at boot, control by other apps, overwriting files | Avvio all\'accensione, controllo da altre app, sovrascrittura dei file | 10 |
| fork_settings_syncthing_options_summary | Device name, connections and Web GUI | Nome del dispositivo, connessioni e Web GUI | 10 |
| fork_settings_needs_syncthing | Available while Syncthing runs | Disponibile mentre Syncthing è in esecuzione | 5 |
| fork_settings_troubleshooting_summary | Log, issue report and database reset | Log, segnalazione di problemi e azzeramento del database | 10 |
| fork_settings_experimental_summary | Tor and proxies | Tor e proxy | 10 |
| fork_settings_about_summary | Versions, licences and privacy policy | Versioni, licenze e informativa sulla privacy | 10 |
| fork_backup_description | Backups hold your device ID, folders, devices and app settings, never your synced files. | I backup contengono l\'ID del dispositivo, le cartelle, i dispositivi e le impostazioni dell\'app, mai i file sincronizzati. | 9 |
| fork_backup_section_automatic | Automatic backup | Backup automatico | 9 |
| fork_backup_section_password | Password | Password | 9 |
| fork_backup_section_restore | Restore | Ripristino | 9 |
| fork_backup_section_export | Manual export | Esportazione manuale | 9 |
| fork_backup_switch_title | Back up automatically | Esegui il backup automaticamente | 2 |
| fork_backup_status_up_to_date | Up to date · last backup %1$s | Aggiornato · ultimo backup %1$s | 2 |
| fork_backup_status_change_waiting | Change waiting · last backup %1$s | Modifica in attesa · ultimo backup %1$s | 2 |
| fork_backup_status_none_yet | No backup yet · the first follows your next change | Nessun backup ancora · il primo seguirà la prossima modifica | 2 |
| fork_backup_status_none_due | No backup yet · the first is on its way | Nessun backup ancora · il primo è in arrivo | 2 |
| fork_backup_status_none_failing | No backup yet | Nessun backup ancora | 2 |
| fork_backup_status_failing | Last backup %1$s | Ultimo backup %1$s | 2 |
| fork_backup_status_off_with_backups | Off · last backup %1$s | Disattivato · ultimo backup %1$s | 2 |
| fork_backup_status_off | Off | Disattivato | 2 |
| fork_backup_failure_no_storage | Backup failed: no storage access | Backup non riuscito: nessun accesso alla memoria | 2 |
| fork_backup_failure_folder | Backup failed: can\'t write to the backup folder | Backup non riuscito: impossibile scrivere nella cartella dei backup | 2 |
| fork_backup_failure_space | Backup failed: phone storage is full | Backup non riuscito: memoria del telefono piena | 2 |
| fork_backup_failure_check | Backup failed its check | Il backup non ha superato il controllo | 2 |
| fork_backup_failure_retention | Old backups couldn\'t be removed | Impossibile rimuovere i backup vecchi | 2 |
| fork_backup_failure_password | Automatic backup is off: no password | Backup automatico disattivato: nessuna password | 2 |
| fork_backup_last_tried | Last tried %1$s | Ultimo tentativo %1$s | 2 |
| fork_action_allow_storage | Allow storage access | Consenti l\'accesso alla memoria | 2 |
| fork_action_change_folder | Change folder | Cambia cartella | 2 |
| fork_action_open_storage_settings | Open storage settings | Apri le impostazioni della memoria | 2 |
| fork_action_open_log | Open log | Apri il log | 2 |
| fork_action_set_password | Set password | Imposta la password | 2 |
| fork_backup_internal_path | Internal storage/%1$s | Memoria interna/%1$s | 5 |
| fork_backup_folder_title | Backup folder | Cartella dei backup | 9 |
| fork_backup_folder_summary | %1$s · keeps 5 | %1$s · ne conserva 5 | 9 |
| fork_backup_folder_label | Folder in internal storage | Cartella nella memoria interna | 9 |
| fork_backup_password_title | Backup password | Password dei backup | 7 |
| fork_backup_password_set | Set · protects the device key in every backup | Impostata · protegge la chiave del dispositivo in ogni backup | 7 |
| fork_backup_password_not_set | Not set · needed for automatic backup | Non impostata · necessaria per il backup automatico | 7 |
| fork_backup_password_set_title | Set a backup password | Imposta una password dei backup | 7 |
| fork_backup_password_needed | Automatic backup needs a password. | Il backup automatico richiede una password. | 7 |
| fork_backup_password_explanation | Encrypts the device key in every export and backup. You need it to restore. Older backups keep the password they were made with. | Cifra la chiave del dispositivo in ogni esportazione e backup. Serve per il ripristino. I backup più vecchi mantengono la password con cui sono stati creati. | 7 |
| fork_backup_password_remove | Remove password | Rimuovi la password | 7 |
| fork_backup_password_remove_warning | Automatic backup turns off without a password. | Senza password il backup automatico si disattiva. | 7 |
| fork_backup_password_field | Password | Password | 7 |
| fork_backup_password_show | Show password | Mostra la password | 7 |
| fork_backup_password_hide | Hide password | Nascondi la password | 7 |
| fork_action_cancel | Cancel | Annulla | 7 |
| fork_action_save | Save | Salva | 7 |
| fork_backup_restore_title | Restore a backup | Ripristina un backup | 5 |
| fork_backup_restore_count (plurals) | one: %1$d automatic backup, from %2$s; other: %1$d automatic backups, newest %2$s | one: %1$d backup automatico, del %2$s; other: %1$d backup automatici, il più recente del %2$s | 5 |
| fork_backup_restore_none | No automatic backups yet | Ancora nessun backup automatico | 5 |
| fork_backup_restore_from_file_title | Restore from export file | Ripristina dal file di esportazione | 5 |
| fork_backup_restore_newest | Newest | Più recente | 5 |
| fork_backup_restore_empty | No backups in %1$s. Copy your backup files there, or restore from an export file. | Nessun backup in %1$s. Copia lì i file di backup, oppure ripristina da un file di esportazione. | 5 |
| fork_backup_restore_confirm_title | Restore this backup? | Ripristinare questo backup? | 8 |
| fork_backup_restore_confirm_body | Your setup is replaced with the one from %1$s, and this phone takes over that setup\'s device ID. Turn Syncthing off on the old phone first. If the restore fails, nothing changes. | La tua configurazione viene sostituita con quella del %1$s e questo telefono assume l\'ID dispositivo di quella configurazione. Prima spegni Syncthing sul vecchio telefono. Se il ripristino non riesce, non cambia nulla. | 8 |
| fork_backup_restore_password_label | This backup\'s password | Password di questo backup | 8 |
| fork_backup_restore_password_helper | It also becomes your backup password. | Diventa anche la tua password dei backup. | 8 |
| fork_action_restore | Restore | Ripristina | 8 |
| fork_backup_restored | Backup restored | Backup ripristinato | 4 |
| fork_backup_restore_wrong_password | Restore failed: wrong password | Ripristino non riuscito: password errata | 4 |
| fork_backup_export_file_title | Export file | File di esportazione | 9 |
| fork_backup_export_file_label | File in internal storage | File nella memoria interna | 9 |
| fork_backup_export_title | Export configuration | Esporta la configurazione | 3 |
| fork_backup_export_last | Last exported %1$s | Ultima esportazione %1$s | 3 |
| fork_backup_export_never | Not exported yet | Non ancora esportata | 3 |
| fork_backup_exported | Configuration exported | Configurazione esportata | 4 |
| fork_backup_restored_from_file | Configuration restored | Configurazione ripristinata | 4 |
| fork_backup_export_failed_reason | Export failed: %1$s | Esportazione non riuscita: %1$s | 3 |
| fork_backup_export_failed | Export failed | Esportazione non riuscita | 3 |
| fork_backup_export_confirm_title | Replace the export file? | Sostituire il file di esportazione? | fix pass |
| fork_backup_export_confirm_body | The export from %1$s is overwritten. To keep it, copy it somewhere else first. | L\'esportazione del %1$s viene sovrascritta. Per conservarla, prima copiala altrove. | fix pass |
| fork_backup_export_confirm_action | Replace | Sostituisci | fix pass |
| fork_backup_restore_failed_reason | Restore failed: %1$s | Ripristino non riuscito: %1$s | 4 |
| fork_backup_restore_failed | Restore failed. Nothing changed. | Ripristino non riuscito. Non è cambiato nulla. | 4 |
| fork_backup_reason_no_storage | no storage access | nessun accesso alla memoria | 3 |
| fork_backup_reason_folder | can\'t write to the folder | impossibile scrivere nella cartella | 3 |
| fork_backup_reason_space | phone storage is full | memoria del telefono piena | 3 |
| fork_backup_reason_check | the file failed its check | il file non ha superato il controllo | 3 |

---

### Task 1: Spec changes for the backup controls

**Files:** change `docs/specs/auto-config-backup/SPEC.md`, its `SPEC-history.md`, `docs/specs/ui-design/SPEC.md`, its `SPEC-history.md`
**Depends on:** none
**Provides:** the rule text Tasks 2 to 10 build to

- [x] In auto-config-backup:
  - **R13:** add to the Rule: "Returning from a fix (storage access granted, backup folder changed, password set) schedules a backup at once when the feature is on." Add to its Acceptance: "with a 'no storage access' failure recorded and access granted, returning to the screen schedules the job with no delay."
  - **R15:** replace "in the Import & Export screen" with "in Backup and restore".
  - **R16:** add two rows: `manual_export_last_success` (time of the last good manual export, status) and `manual_export_last_failure` (time and reason of the last failed manual export or restore from the export file, status).
  - **R17:** in the status row, the summary follows ui-design R29 ("Up to date" or "Change waiting" with the last backup's date and time); add a row "restore from export file: restores the manual export through the same confirmation and password rules as a backup".
  - **R22:** the last table row reads "the status keys of R16 | `auto_backup_last_*`, `manual_export_last_*` | the backup job and the manual export".
  - Set each changed rule's **Since** to `2026-12-01 · owner · backup screen controls`.
- [x] In ui-design **R29**, add two rows to the Values table, because "the first follows your next change" is untrue in both cases: "on, no backup yet, a change already waiting (as right after turning on)" gives "No backup yet · the first is on its way"; "on, failing, no backup yet" gives "No backup yet" (the failure row says why). Set its Since to `2026-12-01 · owner · confirmed with the backup-screen plan`.
- [x] In ui-design **R15**, add a Values table with the eight entries and their summaries (the English of the `fork_settings_*_summary` rows in the String table; Syncthing options shows `fork_settings_needs_syncthing` while Syncthing is not running). Set its Since to `2026-12-01 · owner · summaries drafted in the backup-screen plan`.
- [x] Append one history line per changed rule to each spec's `SPEC-history.md` (`- 2026-12-01 · Rnn · changed · <what> · owner`).
- [x] Run speccheck on both specs against `origin/main` (`--write-index` if it reports an out-of-date list). Expected: 0 BLOCK; ASK only for the rules changed here, approved with this plan. If speccheck reads a bare rule number in one spec as its own, name the other spec in words, as step 2 did.
- [x] Commit: `docs(specs): backup screen controls, export status keys, settings summaries`.

### Task 2: Backup status and failure row (R29, R30)

**Files:** create `backup/ui/BackupDates.kt`, `backup/ui/AutoBackupStatus.kt`; strings (Task 2 rows); test `backup/ui/AutoBackupStatusTest.kt`
**Depends on:** none
**Provides:**
- `object BackupDates { fun dateTime(millis: Long, locale: Locale = Locale.getDefault(), zone: TimeZone = TimeZone.getDefault()): String; fun date(millis: Long, locale, zone): String }`;
- `enum class FixAction(@StringRes val label: Int) { ALLOW_STORAGE, CHANGE_FOLDER, OPEN_STORAGE_SETTINGS, OPEN_LOG, SET_PASSWORD }`;
- `data class FailureRow(@StringRes val title: Int, val lastTriedMillis: Long, val action: FixAction)`;
- `object AutoBackupStatus`:
  - `fun summary(res: Resources, enabled: Boolean, lastSuccess: Long, changeWaiting: Boolean, failure: AutoBackupPrefs.Failure?): String`;
  - `fun failureRow(lastSuccess: Long, failure: AutoBackupPrefs.Failure?): FailureRow?` (null unless the failure is newer than `lastSuccess`);
  - `fun fixFor(reason: AutoBackupPrefs.FailureReason): FixAction`.
  - The caller passes `AutoBackupPrefs.isEnabled`, the `auto_backup_last_success` value (0 when none), `AutoBackupScheduler.pendingChangeAt(ctx) > 0` and `AutoBackupPrefs.lastFailure`.

- [x] Write `AutoBackupStatusTest` first, with `Locale.UK` and UTC:
  - `summary_followsR29Table` (`// SPEC:ui-design:R29`). Table-driven over:
    - on, success 25 Nov 2026 14:02, no change, no failure: "Up to date · last backup 25 Nov 2026, 14:02";
    - on, same, change waiting: "Change waiting · last backup 25 Nov 2026, 14:02";
    - on, no success, no change waiting: "No backup yet · the first follows your next change";
    - on, no success, change waiting: "No backup yet · the first is on its way";
    - on, failure 21 Nov 10:02 newer than success 20 Nov 09:14: "Last backup 20 Nov 2026, 09:14";
    - on, failing with no success: "No backup yet";
    - off, success 20 Nov 09:14: "Off · last backup 20 Nov 2026, 09:14";
    - off, none: "Off".
  - `failureRow_followsR30Table` (`// SPEC:ui-design:R30`): each `FailureReason` gives its title and action (NO_STORAGE_ACCESS "Backup failed: no storage access" ALLOW_STORAGE; FOLDER_NOT_WRITABLE "Backup failed: can't write to the backup folder" CHANGE_FOLDER; OUT_OF_SPACE "Backup failed: phone storage is full" OPEN_STORAGE_SETTINGS; CHECK_FAILED "Backup failed its check" OPEN_LOG; RETENTION_FAILED "Old backups couldn't be removed" OPEN_LOG; PASSWORD_REMOVED "Automatic backup is off: no password" SET_PASSWORD); last tried reads "Last tried 21 Nov 2026, 10:02".
  - `failureRow_hiddenWhenOlderThanLastSuccess` and `failureRow_shownWhenPasswordRemovedWhileOff`.
  - `actionLabels_areTheR30Words`.
- [x] Run `:app:testDebugUnitTest --tests com.nutomic.syncthingandroid.backup.ui.AutoBackupStatusTest`. Expected: compilation fails with `Unresolved reference 'AutoBackupStatus'`.
- [x] Add the Task 2 strings (English and Italian), write the two files, run again. Expected: 4 tests, 0 failures. Also run `ForkStringsItalianTest`. Expected: 0 failures.
- [x] Commit: `feat(backup): status summary and failure row for the backup screen (r29, r30)`.

### Task 3: Manual export status keys and failure reasons (R32; backup R16, R22)

**Files:** change `backup/AutoBackupPrefs.java`; create `backup/ui/ConfigResult.kt`; strings (Task 3 rows); tests `backup/AutoBackupPrefsTest.java` (extend), `backup/ui/ConfigResultTest.kt`
**Depends on:** Task 1 (rule text). It shares no code files with Task 2.
**Provides:**
- In `AutoBackupPrefs`: `KEY_EXPORT_LAST_SUCCESS = "manual_export_last_success"` and `KEY_EXPORT_LAST_FAILURE = "manual_export_last_failure"`, both in `STATUS_KEYS` (so `isRuntimeKey` covers them, backups leave them out and imports keep the device's own values).
  - `enum ManualOp { EXPORT, RESTORE }`: which manual operation failed, so a failed restore from the export file shows on the "Restore from export file" row, never as "Export failed" on the Export row.
  - `recordExportSuccess(prefs, long)` clears an EXPORT failure only.
  - `recordManualFailure(prefs, long, ManualOp, @Nullable FailureReason)` stores "millis;OP;REASON", with null stored as "OTHER".
  - `recordRestoreFromFileSuccess(prefs)` clears a RESTORE failure only.
  - `@Nullable ManualFailure lastManualFailure(prefs)` returns `time`, `op` and a nullable `reason`.
- `sealed interface ConfigResult { object Done; object WrongPassword; data class Failed(val reason: AutoBackupPrefs.FailureReason?) }` in `backup/ui/ConfigResult.kt`;
- `object ConfigResults`:
  - `fun classify(e: Throwable?, haveStorageAccess: Boolean, folderWritable: Boolean, freeBytes: Long): AutoBackupPrefs.FailureReason?`: no access gives NO_STORAGE_ACCESS; folder not writable gives FOLDER_NOT_WRITABLE; an `IOException` whose message contains "ENOSPC" or `freeBytes < AutoBackupWriter.MIN_FREE_BYTES` gives OUT_OF_SPACE; `ConfigArchive.Check` problems give CHECK_FAILED via `fromCheck`; else null;
  - `fun fromCheck(check: ConfigArchive.Check): ConfigResult` (CANNOT_OPEN gives WrongPassword; MISSING_ZIP, a file that is not there, gives Failed(null), so it reads "Restore failed. Nothing changed." and never blames the folder; MISSING_REQUIRED_ENTRY and NOT_ENCRYPTED_BUT_PASSWORD_SET give Failed(CHECK_FAILED); OK gives Done);
  - `fun exportRowSummary(res, success: Long, failure: ManualFailure?): String` ("Last exported %s", "Not exported yet", or "Export failed: <reason>" / "Export failed"; a RESTORE failure is ignored here);
  - `fun restoreFromFileRowSummary(res, path: String, failure: ManualFailure?): String` (the path, or "Restore failed: <reason>" / "Restore failed. Nothing changed." for a RESTORE failure);
  - `fun snackbar(res, result: ConfigResult, export: Boolean): String` and `fun snackbarAction(result): FixAction?` per R32's table.

- [x] Write the tests first:
  - `AutoBackupPrefsTest`: `exportStatusKeys_areStatusKeys` (`// SPEC:auto-config-backup:R16`) and `exportStatusKeys_doNotScheduleABackup` (`// SPEC:auto-config-backup:R22`): writing either key with the feature on schedules no job.
  - `ConfigResultTest` (`// SPEC:ui-design:R32` on each):
    - `classify_mapsEachCause`;
    - `fromCheck_cannotOpenIsWrongPassword`;
    - `exportRowSummary_successFailureAndNever` ("Last exported 18 Nov 2026, 20:31", "Export failed: no storage access", "Not exported yet");
    - `restoreFromFileFailure_staysOffTheExportRow` (a RESTORE failure leaves the export row's "Last exported …" and shows on the restore-from-file row);
    - `fromCheck_missingFileIsOtherReason` (MISSING_ZIP gives "Restore failed. Nothing changed." with "Open log");
    - `snackbar_followsR32Table` (every row of R32 with its action);
    - `exportFailure_survivesUntilNextSuccess` (a recorded failure is read back after a new `SharedPreferences` instance; a success clears it).
  - In `ConfigArchiveTest` or `ConfigImporterTest`, whichever already checks the status keys: `importKeepsExportStatusKeys` (`// SPEC:auto-config-backup:R16`).
- [x] Run `--tests com.nutomic.syncthingandroid.backup.*` and the importer test. Expected: compilation fails on `KEY_EXPORT_LAST_SUCCESS`.
- [x] Implement; add the Task 3 strings. Run again. Expected: all pass, the existing backup tests unchanged.
- [x] Commit: `feat(backup): remember manual export results and name their causes (r32)`.

### Task 4: Export and restore calls that say why (R31, R32)

**Files:** change `service/SyncthingService.java`; create `backup/ui/RestorePassword.kt`; strings (Task 4 rows); test `backup/ui/RestorePasswordTest.kt`
**Depends on:** Task 3 (`ConfigResult`, `ConfigResults`, the export status keys)
**Provides:**
- In `SyncthingService`:
  - `public ConfigResult exportConfigResult()`: runs today's export, records `recordExportSuccess`, or `recordManualFailure` with `ManualOp.EXPORT` and `ConfigResults.classify`, and returns the result. `exportConfig()` keeps its boolean by delegating.
  - `public ConfigResult restoreConfigFrom(File zip, String password)`: today's gated import with a given archive and password. It returns `ConfigResults.fromCheck` before staging, `Failed(null)` for a staging or commit problem, and `Done` after a commit. On `Done` it applies `RestorePassword.adopt`. Restoring from the export file records its own result: a failure with `ManualOp.RESTORE`, a success with `recordRestoreFromFileSuccess` (the export date is left alone). `importConfig()` keeps its boolean by delegating with the export file and the set password.
- `object RestorePassword { fun adopt(prefs: SharedPreferences, entered: String?, setBefore: String) }`: when no password was set before and `entered` is not empty, it becomes `PREF_BACKUP_PASSWORD` (backup R17).

- [x] Write `RestorePasswordTest` first (`// SPEC:auto-config-backup:R17`): `adopt_setsEnteredPasswordWhenNoneSet`, `adopt_keepsExistingPassword`, `adopt_ignoresEmptyEntry`.
- [x] Run it. Expected: `Unresolved reference 'RestorePassword'`.
- [x] Implement `RestorePassword`, then the two service methods. Keep `exportConfig()`, `importConfig()` and their callers working, and keep the `AutoBackupGate` wrapping as it is.
- [x] Run `--tests com.nutomic.syncthingandroid.backup.*` and `--tests com.nutomic.syncthingandroid.util.*`. Expected: all pass. The service glue is checked on the phones (Task 11).
- [x] Commit: `feat(backup): export and restore results with their causes`.

### Task 5: Restore sources and the restore rows' words (R28, R31)

**Files:** change `backup/BackupFolder.java` (add the stamp parser only); create `backup/ui/RestoreSources.kt`; strings (Task 5 rows); test `backup/ui/RestoreSourcesTest.kt`
**Depends on:** Task 2 (`BackupDates`)
**Provides:**
- `BackupFolder.stampMillis(File f): long`: the UTC time in the name, `-1` if the name does not parse;
- `data class RestoreEntry(val file: File, val timeMillis: Long, val newest: Boolean)`;
- `object RestoreSources`:
  - `fun list(prefs, sharedStorageRoot: File): List<RestoreEntry>` (newest first, from `BackupFolder.list`, only `config-auto-*.zip`);
  - `fun needsPassword(zip: File, setPassword: String, scratch: File): Boolean` (true when `setPassword` is empty or `ConfigArchive.check` gives CANNOT_OPEN with it);
  - `fun restoreRowSummary(res, entries): String` ("5 automatic backups, newest 20 Nov 2026", "1 automatic backup, from 20 Nov 2026", "No automatic backups yet");
  - `fun emptyText(res, relFolder: String): String`;
  - `fun displayPath(res, relPath: String): String` ("Internal storage/backups/syncthing/auto");
  - `fun rowsEnabled(serviceRunning: Boolean): Boolean` and `fun disabledSummary(res): String` ("Available while Syncthing runs").

- [x] Write `RestoreSourcesTest` first (`// SPEC:ui-design:R31` or R28):
  - `list_newestFirstOnlyAutomaticBackups`: three backups, a manual `config.zip` and a `.tmp`; the newest is flagged.
  - `restoreRowSummary_countAndNewestDate`, `restoreRowSummary_none`, `emptyText_namesTheFolder` (the exact R31 sentence).
  - `needsPassword_whenNoneSet`, `needsPassword_whenSetOneDoesNotOpen` (a backup written with "old", the set password "new"), `needsPassword_falseWhenItOpens`. Write archives with `ConfigArchive.writeZip`, as `AutoBackupWriterTest` does.
  - `stampMillis_parsesUtcNameAndSuffix`.
- [x] Run. Expected: `Unresolved reference 'RestoreSources'`.
- [x] Implement; add the Task 5 strings. Run. Expected: all pass.
- [x] Commit: `feat(backup): restore list sources and words (r31)`.

### Task 6: Back up at once after a fix (backup R13)

**Files:** change `backup/AutoBackupScheduler.java`; test `backup/AutoBackupSchedulerTest.java` (extend)
**Depends on:** Task 1
**Provides:** `public static boolean backupAfterFix(Context ctx, Clock clock, boolean storageAccess)`. When the feature is on and a failure is recorded that the fix resolves, it notes a change and schedules the job with no delay, then returns true. The failure is resolved when storage access is now true for NO_STORAGE_ACCESS; and for FOLDER_NOT_WRITABLE and PASSWORD_REMOVED, the caller only calls it after the folder or password changed. Otherwise it does nothing and returns false.

- [x] Write the tests first (`// SPEC:auto-config-backup:R13`):
  - `backupAfterFix_storageGranted_schedulesAtOnce`: a NO_STORAGE_ACCESS failure is recorded and access is now true; one job is pending, with minimum latency 0, read from the `JobScheduler` shadow.
  - `backupAfterFix_noFailure_doesNothing`.
  - `backupAfterFix_featureOff_doesNothing`.
  - `backupAfterFix_storageStillMissing_doesNothing`.
- [x] Run. Expected: `cannot find symbol backupAfterFix`.
- [x] Implement with the existing `noteChange` and `scheduleIn(ctx, 0)`. Run. Expected: all pass.
- [x] Commit: `feat(backup): back up at once after a fix (backup r13)`.

### Task 7: The password dialog (R33)

**Files:** create `settings/backup/BackupPasswordDialog.kt`, `backup/ui/PasswordDialogModel.kt`; strings (Task 7 rows); test `backup/ui/PasswordDialogModelTest.kt`
**Depends on:** Task 6 (`backupAfterFix`)
**Provides:**
- `enum class OpenedFrom { SWITCH, FAILURE_ROW, PASSWORD_ROW }`;
- `data class PasswordDialogModel(@StringRes val title: Int, val needsPasswordLine: Boolean, val showRemove: Boolean)` with `fun of(passwordSet: Boolean, from: OpenedFrom): PasswordDialogModel` (the "Set a backup password" title and the "needs a password" line for SWITCH and FAILURE_ROW with none set);
- `object PasswordDialogActions`:
  - `fun save(ctx, prefs, password: String, from: OpenedFrom, clock: Clock)`: writes `PREF_BACKUP_PASSWORD`. From SWITCH or FAILURE_ROW it also calls `AutoBackupPrefs.setEnabled(prefs, true)`, because automatic backup was on before the password went (the "no password" failure row would otherwise stay with nothing to clear it). Then it calls `backupAfterFix` when a PASSWORD_REMOVED failure is recorded. An empty password does nothing.
  - `fun remove(prefs)`: clears the password; the scheduler's listener turns the feature off (backup R19).
- `@Composable fun BackupPasswordDialog(model, onSave: (String) -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit)`: R33's words. An `OutlinedTextField` with `PasswordVisualTransformation` until the trailing toggle (content descriptions "Show password" / "Hide password") is selected. "Remove password" is a text button with the warning line above it.

- [x] Write `PasswordDialogModelTest` first (`// SPEC:ui-design:R33` on each):
  - `of_followsR33` (title "Backup password" or "Set a backup password"; the "needs a password" line only when opened by the switch with none set; Remove only when set);
  - `save_fromSwitch_setsPasswordAndTurnsOn`;
  - `save_fromFailureRow_turnsBackOnAndSchedules` (a PASSWORD_REMOVED failure recorded; after saving, the feature is on and a job is scheduled at once);
  - `save_fromPasswordRow_leavesSwitchAlone`;
  - `save_emptyDoesNothing`;
  - `remove_turnsAutomaticBackupOff` (`// SPEC:auto-config-backup:R19`, through the scheduler's listener as `AutoBackupSchedulerTest` registers it);
  - `cancel_leavesBothUnchanged` (no call, prefs unchanged).
- [x] Run. Expected: `Unresolved reference 'PasswordDialogModel'`.
- [x] Implement; add the Task 7 strings. Run. Expected: all pass. The masked field is checked on the phones.
- [x] Commit: `feat(backup): backup password dialog (r33)`.

### Task 8: Restore list screen and confirmation (R31)

**Files:** create `settings/backup/RestoreBackupScreen.kt`, `settings/backup/RestoreConfirmDialog.kt`, `backup/ui/RestoreConfirmModel.kt`; change `settings/SettingsNavigation.kt` (one route `SettingsRoute.RestoreBackup`, its `fromString` case "restore_backup", and its entry); strings (Task 8 rows); test `backup/ui/RestoreConfirmModelTest.kt`
**Depends on:** Tasks 4 (`restoreConfigFrom`) and 5 (`RestoreSources`)
**Provides:**
- `data class RestoreConfirmModel(val body: String, val showPassword: Boolean, val showHelper: Boolean)` with `fun of(res, entryTime: Long, needsPassword: Boolean, passwordSet: Boolean)`.
- The screen lists `RestoreSources.list` with date and time per row and "Newest" on the first. The empty state shows `emptyText` and a "Restore from export file" action, which opens the same confirmation for the export file.
- Choosing a row opens `RestoreConfirmDialog`. "Restore" runs `restoreConfigFrom` on `Dispatchers.IO` and shows `ConfigResults.snackbar` in a `SnackbarHost`. A WrongPassword result keeps the dialog open, with the field and the message. After `Done`: apply the theme pref, run `evaluateRunConditions()` (as today's import does) and stay on the screen.

- [x] Write `RestoreConfirmModelTest` first (`// SPEC:ui-design:R31`): `of_bodyNamesTheBackupTime` (the exact R31 body with "24 Nov 2026, 21:40"); `of_passwordFieldOnlyWhenNeeded`; `of_helperOnlyWhenNoPasswordSet`.
- [x] Run. Expected: `Unresolved reference 'RestoreConfirmModel'`.
- [x] Implement the model, then the screen, dialog and route; add the Task 8 strings. Run the model test and `:app:compileDebugKotlin`. Expected: all pass, BUILD SUCCESSFUL.
- [x] Commit: `feat(backup): restore list and confirmation (r31)`.

### Task 9: The Backup and restore screen (R28, R30, R32)

**Files:** create `settings/backup/SettingsBackupScreen.kt`, `backup/ui/BackupScreenRows.kt`; change `settings/SettingsNavigation.kt` (the `SettingsRoute.ImportExport` entry points at the new screen; the route and its deep-link string stay); strings (Task 9 rows); test `backup/ui/BackupScreenRowsTest.kt`
**Depends on:** Tasks 2, 3, 5, 6, 7, 8
**Provides:**
- `data class BackupRow(val kind: RowKind, @StringRes val title: Int, val summary: String, val enabled: Boolean, val error: Boolean)`, with `enum class RowKind { DESCRIPTION, SWITCH, FAILURE, FOLDER, PASSWORD, RESTORE, RESTORE_FROM_FILE, EXPORT_FILE, EXPORT }`;
- `object BackupScreenRows { fun build(res, state: BackupScreenState): List<BackupRow> }`, where `data class BackupScreenState(enabled, lastSuccess, changeWaiting, failure, relFolder, passwordSet, entries, exportRelPath, exportSuccess, exportFailure, serviceRunning)`;
- the screen:
  - draws the rows under the four R28 sections;
  - re-reads the state on `ON_RESUME`, and there calls `backupAfterFix(ctx, Clock.SYSTEM, PermissionUtil.haveStoragePermission(ctx))`;
  - the switch row: with no password set, it opens the password dialog in switch mode; otherwise it calls `AutoBackupPrefs.setEnabled`;
  - the failure row opens its `FixAction`: the permission intent, the folder dialog, `Settings.ACTION_INTERNAL_STORAGE_SETTINGS`, `LogActivity`, or the password dialog with `OpenedFrom.FAILURE_ROW` (the password row opens it with `PASSWORD_ROW`);
  - the folder and export-file rows open text-field dialogs for `KEY_REL_FOLDER` and `PREF_BACKUP_REL_PATH_TO_ZIP`. Saving the folder calls `backupAfterFix` when a FOLDER_NOT_WRITABLE failure is recorded;
  - export runs on `Dispatchers.IO`, stays on the screen, and shows the R32 snackbar with its action;
  - "Restore from export file" opens the same `RestoreConfirmDialog` as the restore list (Task 8), with the export file's date and `RestoreSources.needsPassword` for it (R32);
  - each row keeps its own result: the export row its last export, the restore-from-file row its last failed restore.

- [x] Write `BackupScreenRowsTest` first (`// SPEC:ui-design:R28` unless noted):
  - `build_rowsInR28Order` (with a failure: DESCRIPTION, SWITCH, FAILURE, FOLDER, PASSWORD, RESTORE, RESTORE_FROM_FILE, EXPORT_FILE, EXPORT; without one, no FAILURE);
  - `build_usesR28Words` (description, "Internal storage/backups/syncthing/auto · keeps 5", password set and not set, restore summary, export file path, export summary);
  - `build_restoreRowsDisabledWithoutSyncthing` (both disabled, summary "Available while Syncthing runs");
  - `build_exportFailureInErrorColour` (`// SPEC:ui-design:R32`).
- [x] Run. Expected: `Unresolved reference 'BackupScreenRows'`.
- [x] Implement; add the Task 9 strings. Run the test and `:app:compileDebugKotlin`. Expected: all pass.
- [x] Commit: `feat(backup): backup and restore screen (r28, r30, r32)`.

### Task 10: Settings root order and summaries (R15)

**Files:** change `settings/SettingsRootScreen.kt`; create `settings/SettingsRootEntries.kt`; strings (Task 10 rows); test `settings/SettingsRootEntriesTest.kt`
**Depends on:** Task 9 (`fork_settings_backup_title`)
**Provides:**
- `enum class RootEntry { RUN_CONDITIONS, BACKUP, USER_INTERFACE, BEHAVIOUR, SYNCTHING_OPTIONS, TROUBLESHOOTING, EXPERIMENTAL, ABOUT }`, each with `@StringRes title` and `@StringRes summary`. The titles are today's upstream keys, except BACKUP, which uses `fork_settings_backup_title`.
- `fun RootEntry.summary(serviceRunning: Boolean): Int` (SYNCTHING_OPTIONS gives `fork_settings_needs_syncthing` when not running).
- `SettingsRootScreen` draws `RootEntry.entries` in order, each with its summary. It keeps today's routes and the enabled rule for Syncthing options.

- [x] Write `SettingsRootEntriesTest` first (`// SPEC:ui-design:R15`): `entries_inR15Order`; `everyEntry_hasASummary`; `syncthingOptions_summaryWhileStopped`.
- [x] Run. Expected: `Unresolved reference 'RootEntry'`.
- [x] Implement; add the Task 10 strings. Run the test and `:app:compileDebugKotlin`. Expected: all pass.
- [x] Commit: `feat(settings): settings root order and summaries (r15)`.

### Task 11: Device run (R28, R31, backup R17, R36)

**Files:** none; results go in the plan's progress log
**Depends on:** Tasks 1 to 10, pushed as a PR so CI builds and signs the debug APK
**Provides:** the device acceptance of ui-design R28 and R31 and backup R17

- [x] Push `feat/backup-screen` and open the PR against `haziaferi/syncthing-fork-fork` (owner's go-ahead first), then download the signed debug APK from CI.
- [x] Install it beside the release app on the LE2123 (API 34) and the A6013 (API 30); never over the release app. The owner grants the debug app's onboarding permissions.
- [x] Check, in light and dark, on both phones:
  - the root order and summaries;
  - the backup screen's rows and words;
  - turning the switch on with no password, which opens "Set a backup password", and "Save" turns it on;
  - a change in the debug app shows "Change waiting", then "Up to date" after the backup;
  - the masked password field and its toggle;
  - export, which stays on the screen with "Configuration exported" and the new date;
  - an export to an unwritable path ("Export failed: can't write to the folder"), still on the row after leaving and coming back;
  - the restore list;
  - TalkBack reads each row's title and summary;
  - at 320 dp and 200% text, the paths wrap at "/".
- [x] Restore (R31 and backup R17 acceptance): make at least two backups with password "A", change the password to "B", clear the debug app's data, restore the second-newest backup, enter "A" when the field appears, and see "Backup restored".
- [x] Measure the text and icon contrast of the failure row, the snackbars and the dialogs on screenshots (R36): 7:1 for text under 24 sp, 3:1 for icons.
- [x] Restore the phones' dark mode and contrast, uninstall the debug app when the owner is done with it, and log the results.

## Proof for the whole plan

- `:app:testDebugUnitTest :app:lintDebug` passes: 274 tests before the plan plus the new ones, 7 skipped, 0 failures; lint 0 errors / 5 warnings, as on `main`.
- `python .github/scripts/fork_resource_check.py --base origin/main` exits 0.
- speccheck on both specs against `origin/main`: 0 BLOCK, ASK only for the rules Task 1 changes.
- `git diff origin/main --stat -- 'app/src/main/res/values*/strings.xml' 'app/src/main/res/values*/themes.xml'` prints nothing (R41).
- Task 11's device run is logged, with the restore ending in "Backup restored".

## Progress

- Run started 2026-12-01, subagent mode (as for step 2), one task at a time for CPU. Worktree build-logs/wt-backup-screen, branch feat/backup-screen from b0ad7775 (abe4e7ac plus the two plan documents of PR #15). Baseline: 274 tests, 7 skipped, 0 failures; lint 0 errors / 5 warnings (2026-11-28, same code).
- Owner, 2026-12-01: every layout decision made in this pass is a quick fix to get the app to a working state; it will be refined afterwards. Implementers take the simplest layout that meets the rule and note open layout questions in their report instead of asking.
- Task 1: blocked once — speccheck BLOCKs every unchanged file that cites a changed rule (12, in the backup tests and the core plan); REPORT: R13's Rule over three sentences. Runner: move the new R13 sentence into its events table; commit with the test BLOCKs; note the change in the core plan now; Tasks 3 and 6 edit the citing tests (Task 3 also adds a ContentHashTest check that the export status keys are left out of the hash); the runner settles AutoBackupWriterTest at the end.
- Task 1: done — commit c8f6d2ab — runner review of the spec diff: matches (R13 row, R15/R16/R17/R22, ui-design R15 table and R29 rows, history lines). Speccheck: ui-design 0 BLOCK, 2 ASK (R15, R29, approved); auto-config-backup 8 BLOCK (test files citing changed rules, cleared by Tasks 3 and 6 and the runner), 3 ASK (R13, R15, R17, approved), 0 REPORT.
- Task 2: done — commit 36fb59fd — implementer's AutoBackupStatusTest 5 tests + ForkStringsItalianTest 5 tests, 0 failures; review approved (all 20 strings match the table in both languages). Low, left open: summary() has defaulted locale/zone parameters; a vague test comment; values() vs entries. Runner's proof run folded into the next build (CPU).
- Task 3: done — commit 8a72a0f6 — implementer: backup.*, ConfigImporterTest, ForkStringsItalianTest 0 failures (ConfigResultTest 8, AutoBackupPrefsTest 8, ContentHashTest 4, ConfigImporterTest 28 with 2 skipped); review approved. Five snackbar/restore strings listed under Task 4 were added here (Task 4 adds only fork_backup_restored). Low, left open: classify reads ENOSPC from the message only, not the cause chain; PASSWORD_REMOVED/RETENTION_FAILED fall to the generic text (cannot happen manually); success clears are read-then-write; AutoBackupPrefsTest uses a helper from AutoBackupSchedulerTest (re-run after Task 6).
- Task 6: done — commit b3a7df8c — implementer's AutoBackupSchedulerTest 12 tests, 0 failures; review approved. Low, left open: while a run is in progress the fix's change waits for the normal debounce, not 0 (comment worth adding); FOLDER_NOT_WRITABLE / PASSWORD_REMOVED / unrelated-reason and in-progress cases untested.
- Task 4: done — commit ea52499b — implementer: backup.* and util.* 0 failures (RestorePasswordTest 3); review approved (callers keep their booleans, gate intact, a failed restore rolls back, password adopted only after a commit). Low, carried: restore-from-file is recognised by File.equals with getBackupZipFile(), so Tasks 8 and 9 must build the export file the same way (or the end fix pass adds an explicit flag); a wrong password on the export file is stored as OTHER, so the row reads 'Restore failed. Nothing changed.' while the snackbar says wrong password (end fix pass).
- Task 5: done — commit 0122d302 — implementer: RestoreSourcesTest 11, ForkStringsItalianTest 5, BackupFolderTest 6, 0 failures; review approved. Low, left open: list parses each stamp twice; needsPassword is true for any backup when no password is set (automatic backups are always encrypted, backup R05, so this is right); restoreRowSummary has defaulted locale/zone.
- Runner: Task 8 makes SyncthingService.getBackupZipFile() public and the screens pass it, so the restore-from-file comparison holds (resolves Task 4's path Low).
- Task 7: done — commit e7fd8954 — implementer: PasswordDialogModelTest 7, ForkStringsItalianTest 5, 0 failures; review approved. For the end fix pass: Medium, cancel_leavesBothUnchanged asserts only its own setup; Low, the typed password is held with rememberSaveable (saved-instance Bundle, can reach disk) — use remember. Low, left open: storageAccess passed as true for the PASSWORD_REMOVED fix (correct: no storage check for that reason); the failure-row test does not assert the zero delay; save/remove take prefs while backupAfterFix reads the default ones.
- Task 8: review — needs fixes. High: a list restore's snackbar reads 'Configuration restored' (R31 requires 'Backup restored'). Medium: snackbar lost when the restored theme recreates the activity; a missing export file opens the confirmation with a 1970 date; no guard against two quick taps starting two restores. Fix round 1 (with Lows 1, 2, 3, 5: wrong-password field when none was shown, theme read from prefs directly, password not in saved state, busy reset on error) queued until Task 9's build finishes (same worktree).
- Task 9: implementer done — commit c3461c64 — BackupScreenRowsTest 6, ForkStringsItalianTest 5, compileDebugKotlin, resource check 0; added fork_backup_switch_title (Task 2 had missed it). Task 8 fix round 1 sent (also covers Task 9's missing-export-file call site). Task 9 review started.
- Task 9: review approved (no Critical/High). Left open for the end-of-branch fix pass: Medium, export and restore-from-file share one stored failure, so a later restore failure hides a failed export (plan data model); Low, the switch-off path opens the password dialog when no password is stored (check direction first; use setEnabled's result); Low, the snackbar runs in the activity scope and hangs if the screen is left; Low, commit() on the main thread and possible lint ApplySharedPref; Low, ON_RESUME reschedules on each resume while FOLDER_NOT_WRITABLE is recorded; Low, path fields accept ".."; style, DEFAULT_EXPORT_REL_PATH duplicated.
- Task 8: fix round 1 done (d806dce4); fix round 2 done (db8af85b, same restore safety on SettingsBackupScreen plus Task 9 Lows a–c: switch-off path, snackbar scope, apply()). RestoreConfirmModelTest 7, BackupScreenRowsTest 6, compileDebugKotlin. Scoped re-review started.
- Task 10: started (base db8af85b).
- Task 8: done — commits e7da316b, d806dce4, db8af85b — scoped re-review approved (all findings fixed). Left open: Low, RestoreBackupScreen still shows its snackbar from the activity scope (use rememberCoroutineScope as SettingsBackupScreen does); Low, themeMode's Int fallback untested. Runner proof run folded into the end-of-plan full suite.
- Task 10: implementer done — commit 139319f5 — SettingsRootEntriesTest 3, ForkStringsItalianTest 5, compileDebugKotlin. Review started; full suite + lint started at the same time.
- Task 10: done — commit 139319f5 — review approved. Left open (Low): everyEntry_hasASummary checks non-empty only (assert each key); entries_inR15Order checks only BACKUP's title; extra blank line SettingsRootScreen.kt:76; no screen-level test of routes/enabled rule.
- Runner proof run (all tasks, HEAD 139319f5): testDebugUnitTest → 333 tests, 10 skipped, 0 failures (baseline 274/7/0); lintDebug → 0 errors, 19 warnings (baseline 5; new: ApplySharedPref, UseKtx, LocalContextResourcesRead ×2, UsableSpace); fork_resource_check exit 0; speccheck run-conditions clean, ui-design 0 BLOCK 2 ASK (R15, R29: owner-decided in this plan), auto-config-backup 1 BLOCK (R13: AutoBackupWriterTest cites it, unchanged) 3 ASK (R13, R15, R17: owner-decided).
- Whole-branch review started (b0ad7775..139319f5).
- Whole-branch review: needs fixes — High 1 (restore on a cleared install turns auto-backup off with a false PASSWORD_REMOVED: password written in a second commit after the listener fires); Medium 1 (R30 retention row never shows: equal timestamps); deviations (restore list rows enabled while stopped; missing R32 action); Lows 1-5. Medium 2 (export overwrites config.zip without confirmation) asked of the owner. Fix pass started with these plus the logged open items; accepted limit: export and restore-from-file share one failure key.
- Fix pass done — commits 8fcf4d24, c866cd48, bb44a81e, 2cc9f005 — testDebugUnitTest 341 tests, 0 failures, 10 skipped (host: symlinks, POSIX rename); lint 0 errors 16 warnings; resource check 0. Notes: wrong password stored as a new WRONG_PASSWORD manual value; a refused second manual operation shows the generic failure (no busy string). Owner decided 2026-12-01: export asks first only when the export file exists (new R32 words: Replace the export file? / The export from %1$s is overwritten. To keep it, copy it somewhere else first. / Replace). Sent with the unencrypted-export-with-password-set fix as fix pass part 2.
- Fix pass part 2 done — d1e18212 (export confirm, r32), fcd1f5d8 (unencrypted export with a password set, r17), 1d59a0db (r32 wording trimmed to three sentences) — 346 tests, 0 failures, 10 skipped; lint 0 errors 16 warnings; resource check 0; speccheck ui-design 0 BLOCK. Scoped re-review started.
- Fix pass re-review: all branch-review items and owner decision A fixed. New from part 2: Medium, unencrypted config-auto-*.zip now restores without a password (runner narrows to the export file only, per backup R05; no owner ruling needed); Low, corrupt unencrypted file loops on wrong password; Low, double tap on Export shows a false failure. Fix pass part 3 started.
- Fix pass part 3 done — 3e05317f — 348 tests, 0 failures, 10 skipped; lint 0 errors 16 warnings; resource check 0; speccheck 0 BLOCK both specs. Scoped re-review started.
- Part 3 re-review: items 1, 3, 4 fixed; item 2 partly (an unreadable automatic backup with isEncrypted unknown still loops on the password: Medium). Part 4 sent (that plus the exporting-flag reset on an IO exception). Left open (Low): an encrypted file with corrupt entry data, opened with the right password, reads wrong password (zip4j gives the same error); no test drives restoreConfigFrom end to end for the refusal.
- Fix pass part 4 done — 6e68a4cd — checked by the runner (diff read). Verification gate at 6e68a4cd: testDebugUnitTest 348 tests, 0 failures, 10 skipped (host-only skips); lint 0 errors, 16 warnings (ApplySharedPref 10, UseKtx 4, UsableSpace 2); fork_resource_check 0; speccheck 0 BLOCK on all three specs (ASK only for owner-decided rules); 21 commits, all signed off. Tasks 1-10 done; Task 11 (device run) waits for the owner's go-ahead to push.
- Owner: "Push and open". Pushed feat/backup-screen (6e68a4cd); PR https://github.com/haziaferi/syncthing-fork-fork/pull/16 opened. Task 11 waits for the CI debug APK.
- Pre-merge gap check (owner asked): no High. Fixed in e1432991: typed password in BackupPasswordDialog now in remember; R32 Acceptance sentence; R17 Since names both sources. Kept on purpose: SettingsImportExportScreen.kt and the exportConfig/importConfig wrappers (upstream file; avoids modify/delete conflicts on syncs). AutoBackupGateTest stays uncited (no rule covers two manual operations at once).
- Task 11 device run (APK 6e68a4c, signed debug, installed beside release on LE2123 API 34 and A6013 API 30; owner did onboarding):
  - LE2123 (Italian, dark then light): root order and summaries (R15) match; backup screen rows and words match; switch with no password opens "Imposta una password dei backup", Save turns it on with "Nessun backup ancora · il primo è in arrivo"; masked field and show/hide toggle work; Escape/back cancels and leaves it off; export stays on the screen with "Configurazione esportata" and the new date; a second export asks "Sostituire il file di esportazione?" with the file's date; export to Android/data/com.android.chrome/… shows "Esportazione non riuscita: impossibile scrivere nella cartella" with "Cambia cartella", still on the row after leaving and coming back; forced job runs: "Aggiornato · ultimo backup …" then a settings change shows "Modifica in attesa"; restore list newest first with "Più recente".
  - Restore (R31, backup R17): two backups with A, password changed to B, debug data cleared, second-newest restored: wrong password B keeps the dialog with "Ripristino non riuscito: password errata"; A gives "Backup ripristinato"; afterwards auto-backup on, password stored = A, no failure row (High 1 fix confirmed on device).
  - A6013 (English, dark): root and backup screen words match the String table; at 320 dp (wm density 540) and font scale 2.0 the paths wrap at "/" and nothing is clipped; display reset to physical density and font scale 1.0.
  - TalkBack proxy: each clickable row contains its title and summary (uiautomator), so they are read together; TalkBack itself not switched on.
  - Contrast (R36), measured on screenshots: dark failure row 7.03, summaries 7.01, snackbar 11.2, dialog buttons 7.07 — pass; dialog body text 4.81 (dark) / 5.42 (light) and dialog error text 4.82 (dark) — FAIL. Owner decided: fix the new fork dialogs in this PR (onSurface body text, 7:1 error colour), theme-wide fix in a follow-up PR.
  - Snackbar drawn under the navigation bar (lower half clipped) on both screens — fix sent with the contrast fix.
  - Noted, not fixed: two backups made in the same minute look identical in the list (minute-level time); the debug and release apps share the default backup and export paths (matters only with both installed; pruning touches only config-auto-* files).
  - LE2123 dark mode restored (night yes); contrast setting was unset and untouched; A6013 dark mode untouched.
- Device-run fixes: 8f102dbe (dialog text onSurface via theme/DialogColours, error shown as onSurface text + error icon, Restore button primary; snackbar navigationBarsPadding) — 351 tests, 0 failures; lint 0 errors 16 warnings. Pushed e1432991..8f102dbe to PR 16; re-check on the phones with the new CI APK.
- Re-check with APK 8f102db on LE2123: dark dialog body 10.25:1, dialog error text 10.25:1 (onSurface) with error icon 4.82:1, buttons 7.07:1; snackbar fully above the navigation bar; light dialog measured below. Dark mode restored.
- Task 11: done — device run passed on LE2123 and A6013 after fixes 8f102dbe; PR 16 checks 7/7 green at 8f102dbe. Waiting for the owner's merge decision.
- Second pre-merge gap check (2026-12-02): resource check 0 and speccheck 0 BLOCK at 8f102dbe; branch up to date with main; review of e1432991..8f102dbe: merge-ready. Left (Low): DialogColoursTest.container_isWhatAlertDialogDrawsOn compares the role with itself; it goes away when the theme-wide follow-up removes DialogColours. Theme session told to remove the helper only after PR 16 merges.
- Owner: "Merge it". PR 16 squash-merged as d769fa0b (2026-12-02); remote branch deleted; worktree and local branch removed.
