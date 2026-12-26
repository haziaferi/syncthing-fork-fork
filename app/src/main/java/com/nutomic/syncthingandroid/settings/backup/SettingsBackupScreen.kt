package com.nutomic.syncthingandroid.settings.backup

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Environment
import android.provider.Settings
import android.util.Log
import androidx.activity.compose.LocalActivity
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation3.runtime.EntryProviderScope
import androidx.preference.PreferenceManager
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.activities.LogActivity
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.AutoBackupScheduler
import com.nutomic.syncthingandroid.backup.Clock
import com.nutomic.syncthingandroid.backup.ui.AutoBackupStatus
import com.nutomic.syncthingandroid.backup.ui.BackupRow
import com.nutomic.syncthingandroid.backup.ui.BackupScreenRows
import com.nutomic.syncthingandroid.backup.ui.BackupScreenState
import com.nutomic.syncthingandroid.backup.ui.ConfigResult
import com.nutomic.syncthingandroid.backup.ui.ConfigResults
import com.nutomic.syncthingandroid.backup.ui.ExportConfirm
import com.nutomic.syncthingandroid.backup.ui.FixAction
import com.nutomic.syncthingandroid.backup.ui.OpenedFrom
import com.nutomic.syncthingandroid.backup.ui.PasswordDialogActions
import com.nutomic.syncthingandroid.backup.ui.PasswordDialogModel
import com.nutomic.syncthingandroid.backup.ui.RestoreConfirmModel
import com.nutomic.syncthingandroid.backup.ui.RestoreOutcome
import com.nutomic.syncthingandroid.backup.ui.RestoreSources
import com.nutomic.syncthingandroid.backup.ui.RowKind
import com.nutomic.syncthingandroid.permissions.PermissionPrompt
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.SyncthingService
import com.nutomic.syncthingandroid.settings.LocalSettingsNavigator
import com.nutomic.syncthingandroid.settings.LocalSyncthingService
import com.nutomic.syncthingandroid.settings.SettingsRoute
import com.nutomic.syncthingandroid.settings.SettingsScaffold
import com.nutomic.syncthingandroid.util.LocalActivityScope
import com.nutomic.syncthingandroid.util.PermissionUtil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.zhanghai.compose.preference.Preference
import me.zhanghai.compose.preference.PreferenceCategory
import me.zhanghai.compose.preference.SwitchPreference
import java.io.File

private const val TAG = "SettingsBackupScreen"
private const val REQUEST_WRITE_STORAGE = 144
private const val DEFAULT_EXPORT_REL_PATH = "backups/syncthing/config.zip"

fun EntryProviderScope<SettingsRoute>.settingsBackupEntry() {
    entry<SettingsRoute.ImportExport> {
        SettingsBackupScreen()
    }
}

/** Which text-field dialog is open. */
private enum class PathDialog { FOLDER, EXPORT_FILE }

/** The export file, waiting for the restore confirmation; [timeMillis] is its last change. */
private data class PendingFileRestore(
    val zip: File,
    val timeMillis: Long,
    val needsPassword: Boolean,
    val passwordSet: Boolean,
)

/** The fixes that open another screen, so any screen can offer them (spec R30, R32). */
internal fun FixAction.opensAnotherScreen(): Boolean = when (this) {
    FixAction.ALLOW_STORAGE, FixAction.OPEN_STORAGE_SETTINGS, FixAction.OPEN_LOG -> true
    FixAction.CHANGE_FOLDER, FixAction.SET_PASSWORD, FixAction.CHANGE_PASSWORD -> false
}

/** Opens the screen of a fix for which [opensAnotherScreen] is true. */
internal fun openFixScreen(context: Context, activity: Activity?, action: FixAction) {
    when (action) {
        FixAction.ALLOW_STORAGE ->
            activity?.let { PermissionUtil.requestStoragePermission(it, REQUEST_WRITE_STORAGE) }
        FixAction.OPEN_STORAGE_SETTINGS -> try {
            context.startActivity(Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            Log.w(TAG, "No storage settings screen", e)
        }
        FixAction.OPEN_LOG -> context.startActivity(Intent(context, LogActivity::class.java))
        FixAction.CHANGE_FOLDER, FixAction.SET_PASSWORD, FixAction.CHANGE_PASSWORD -> Unit
    }
}

/**
 * The answer to the storage request of [openFixScreen], which up to Android 10 is a runtime
 * permission; SyncthingActivity passes it on for every screen with such a button. Once Android no
 * longer asks, the button would do nothing, so this offers its settings (SPEC:ui-design:R44).
 */
fun onFixPermissionResult(activity: Activity, requestCode: Int, grantResults: IntArray) {
    // An empty result is an interrupted prompt, which is no refusal.
    if (requestCode != REQUEST_WRITE_STORAGE || grantResults.isEmpty() ||
        grantResults[0] == PackageManager.PERMISSION_GRANTED
    ) {
        return
    }
    if (PermissionPrompt.blockedAfterDenial(activity, Manifest.permission.WRITE_EXTERNAL_STORAGE)) {
        PermissionPrompt.blockedDialog(activity, PermissionPrompt.Use.STORAGE, null)
    }
}

/**
 * Backs up at once if the last backup failed for lack of storage access and access is granted now
 * (backup R13). A screen that shows that failure calls this when it resumes.
 */
internal fun retryAfterStorageFix(context: Context, prefs: SharedPreferences) {
    if (AutoBackupPrefs.lastFailure(prefs)?.reason == AutoBackupPrefs.FailureReason.NO_STORAGE_ACCESS) {
        AutoBackupScheduler.backupAfterFix(
            context, Clock.SYSTEM, PermissionUtil.haveStoragePermission(context))
    }
}

/** Reads what the rows show; [BackupScreenState.serviceBound] is set by the caller. */
private fun readState(context: Context, prefs: SharedPreferences, root: File): BackupScreenState =
    BackupScreenState(
        enabled = AutoBackupPrefs.isEnabled(prefs),
        lastSuccess = prefs.getLong(AutoBackupPrefs.KEY_LAST_SUCCESS, 0L),
        changeWaiting = AutoBackupScheduler.pendingChangeAt(context) > 0,
        failure = AutoBackupPrefs.lastFailure(prefs),
        relFolder = (prefs.getString(AutoBackupPrefs.KEY_REL_FOLDER, null) ?: "")
            .ifBlank { AutoBackupPrefs.DEFAULT_REL_FOLDER },
        passwordSet = !prefs.getString(Constants.PREF_BACKUP_PASSWORD, "").isNullOrEmpty(),
        entries = RestoreSources.list(prefs, root, RestoreSources.ownTag(context.filesDir)),
        exportRelPath = (prefs.getString(Constants.PREF_BACKUP_REL_PATH_TO_ZIP, null) ?: "")
            .ifBlank { DEFAULT_EXPORT_REL_PATH },
        exportSuccess = prefs.getLong(AutoBackupPrefs.KEY_EXPORT_LAST_SUCCESS, 0L),
        exportFailure = AutoBackupPrefs.lastManualFailure(prefs),
        serviceBound = false,
    )

/** "Backup and restore" (spec ui-design R28, R30, R32). */
@Composable
fun SettingsBackupScreen() {
    val context = LocalContext.current
    val res = LocalResources.current
    val activity = LocalActivity.current
    val scope = LocalActivityScope.current
    val uiScope = rememberCoroutineScope()
    val navigator = LocalSettingsNavigator.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val service = LocalSyncthingService.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    val root = remember { Environment.getExternalStorageDirectory() }

    val snackbar = remember { SnackbarHostState() }
    var reload by remember { mutableIntStateOf(0) }
    var loaded by remember { mutableStateOf<BackupScreenState?>(null) }
    var passwordFrom by rememberSaveable { mutableStateOf<OpenedFrom?>(null) }
    var pathDialog by rememberSaveable { mutableStateOf<PathDialog?>(null) }
    var pendingRestore by remember { mutableStateOf<PendingFileRestore?>(null) }
    var wrongPassword by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    /** The existing export file's last change, while "Replace the export file?" is open. */
    var replaceExportAt by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(reload) {
        loaded = withContext(Dispatchers.IO) { readState(context, prefs, root) }
    }

    // The job and the scheduler write the status while the screen is open. Other keys the app
    // writes while it runs (backup R22) change nothing on this screen.
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (!AutoBackupPrefs.isRuntimeKey(key) || key in AutoBackupPrefs.STATUS_KEYS) reload++
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    // Back from the permission screen, storage settings or the log: re-read and retry (backup R13).
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                reload++
                // Only storage access is fixed on another screen; the folder and password
                // fixes call backupAfterFix themselves.
                retryAfterStorageFix(context, prefs)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun runFix(action: FixAction) {
        when (action) {
            FixAction.CHANGE_FOLDER -> pathDialog = PathDialog.FOLDER
            FixAction.SET_PASSWORD -> passwordFrom = OpenedFrom.FAILURE_ROW
            // As from the password row: saving there leaves automatic backup as it is.
            FixAction.CHANGE_PASSWORD -> passwordFrom = OpenedFrom.PASSWORD_ROW
            else -> openFixScreen(context, activity, action)
        }
    }

    fun showResult(result: ConfigResult, export: Boolean) {
        uiScope.launch {
            val action = ConfigResults.snackbarAction(result)
            val shown = snackbar.showSnackbar(
                message = if (export) ConfigResults.snackbar(res, result, true)
                else RestoreOutcome.resultText(res, result, true),
                actionLabel = action?.let { res.getString(it.label) },
                duration = if (action != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (shown == SnackbarResult.ActionPerformed && action != null) runFix(action)
        }
    }

    /** Runs the export; the caller has set [exporting], so a second tap starts nothing. */
    fun runExport(svc: SyncthingService) {
        scope.launch {
            val result = try {
                withContext(Dispatchers.IO) { svc.exportConfigResult() }
            } finally {
                exporting = false
            }
            reload++
            showResult(result, true)
        }
    }

    /** Exports at once, or first asks when the export file already exists (R32). */
    fun requestExport() {
        val svc = service ?: return
        if (exporting) return
        exporting = true
        uiScope.launch {
            val existing = try {
                withContext(Dispatchers.IO) {
                    val zip = svc.backupZipFile
                    if (ExportConfirm.needed(zip)) zip.lastModified() else null
                }
            } catch (e: CancellationException) {
                exporting = false
                throw e
            } catch (e: Exception) {
                // The file could not be looked at (e.g. SecurityException): the row stays usable.
                Log.w(TAG, "Cannot check the export file", e)
                exporting = false
                return@launch
            }
            if (existing != null) {
                exporting = false
                replaceExportAt = existing
            } else {
                runExport(svc)
            }
        }
    }

    /** "Replace" in the confirmation. */
    fun confirmExport() {
        replaceExportAt = null
        val svc = service ?: return
        if (exporting) return
        exporting = true
        runExport(svc)
    }

    /** Works out whether the confirmation needs a password field, then opens it (R31, R32). */
    fun chooseExportFile() {
        val svc = service ?: return
        val zip = svc.backupZipFile
        scope.launch {
            if (!zip.exists()) {
                // No confirmation for a missing file: show the failed result (R32).
                val result = restoreMissingFile(svc, zip)
                reload++
                showResult(result, false)
                return@launch
            }
            val setPassword = prefs.getString(Constants.PREF_BACKUP_PASSWORD, "") ?: ""
            // Refused before any confirmation: the restore records and explains it (backup R17).
            val refused = withContext(Dispatchers.IO) {
                RestoreSources.refusesUnencrypted(zip, true, setPassword.isNotEmpty())
            }
            if (refused) {
                val result = withContext(Dispatchers.IO) { svc.restoreConfigFrom(zip, setPassword) }
                reload++
                showResult(result, false)
                return@launch
            }
            val (needs, changed) = withContext(Dispatchers.IO) {
                val scratch = File(context.cacheDir, "restore-check-${System.nanoTime()}").apply { mkdirs() }
                try {
                    RestoreSources.needsPassword(zip, setPassword, scratch, true) to zip.lastModified()
                } finally {
                    scratch.deleteRecursively()
                }
            }
            wrongPassword = false
            pendingRestore = PendingFileRestore(zip, changed, needs, setPassword.isNotEmpty())
        }
    }

    fun restoreFromFile(p: PendingFileRestore, entered: String) {
        val svc = service ?: return
        if (restoring) return
        restoring = true
        scope.launch {
            val password = if (p.needsPassword) entered
            else prefs.getString(Constants.PREF_BACKUP_PASSWORD, "") ?: ""
            val result = try {
                withContext(Dispatchers.IO) { svc.restoreConfigFrom(p.zip, password) }
            } finally {
                restoring = false
            }
            if (result == ConfigResult.WrongPassword) {
                // Show the field when none was shown, so the user can type the password.
                if (!p.needsPassword) pendingRestore = p.copy(needsPassword = true)
                wrongPassword = true
                return@launch
            }
            pendingRestore = null
            wrongPassword = false
            reload++
            var recreates = false
            if (result == ConfigResult.Done) {
                // apply theme from restored config, as the import does
                val theme = RestoreOutcome.themeMode(prefs)
                recreates = theme != AppCompatDelegate.getDefaultNightMode()
                AppCompatDelegate.setDefaultNightMode(theme)
                svc.evaluateRunConditions()
            }
            // A changed theme recreates the activity, which would drop a snackbar: use a toast then.
            if (recreates) {
                Toast.makeText(context, RestoreOutcome.resultText(res, result, true), Toast.LENGTH_LONG).show()
            } else {
                showResult(result, false)
            }
        }
    }

    fun onRowClick(row: BackupRow, state: BackupScreenState) {
        when (row.kind) {
            RowKind.FAILURE ->
                AutoBackupStatus.failureRow(state.lastSuccess, state.failure)?.let { runFix(it.action) }
            RowKind.FOLDER -> pathDialog = PathDialog.FOLDER
            RowKind.PASSWORD -> passwordFrom = OpenedFrom.PASSWORD_ROW
            RowKind.RESTORE -> navigator.navigateTo(SettingsRoute.RestoreBackup)
            RowKind.RESTORE_FROM_FILE -> chooseExportFile()
            RowKind.EXPORT_FILE -> pathDialog = PathDialog.EXPORT_FILE
            RowKind.EXPORT -> requestExport()
            RowKind.DESCRIPTION, RowKind.SWITCH -> Unit
        }
    }

    val state = loaded?.copy(serviceBound = service != null)

    Box {
        SettingsScaffold(title = stringResource(R.string.fork_settings_backup_title)) {
            if (state == null) return@SettingsScaffold
            for (row in BackupScreenRows.build(res, state)) {
                val section = when (row.kind) {
                    RowKind.SWITCH -> R.string.fork_backup_section_automatic
                    RowKind.PASSWORD -> R.string.fork_backup_section_password
                    RowKind.RESTORE -> R.string.fork_backup_section_restore
                    RowKind.EXPORT_FILE -> R.string.fork_backup_section_export
                    else -> null
                }
                if (section != null) {
                    item(key = "section-$section") {
                        PreferenceCategory(title = { Text(stringResource(section)) })
                    }
                }
                item(key = row.kind.name) {
                    when (row.kind) {
                        RowKind.DESCRIPTION -> Preference(title = { Text(row.summary) })
                        RowKind.SWITCH -> SwitchPreference(
                            value = state.enabled,
                            onValueChange = { on ->
                                if (on && !state.passwordSet) {
                                    passwordFrom = OpenedFrom.SWITCH
                                } else {
                                    AutoBackupPrefs.setEnabled(prefs, on)
                                    reload++
                                }
                            },
                            title = { Text(stringResource(row.title)) },
                            summary = { Text(row.summary) },
                        )
                        RowKind.FAILURE -> {
                            val action = AutoBackupStatus.failureRow(state.lastSuccess, state.failure)?.action
                            Preference(
                                icon = {
                                    Icon(Icons.Outlined.ErrorOutline, null, tint = MaterialTheme.colorScheme.error)
                                },
                                title = {
                                    Text(stringResource(row.title), color = MaterialTheme.colorScheme.error)
                                },
                                summary = {
                                    Column {
                                        Text(row.summary)
                                        if (action != null) {
                                            Text(stringResource(action.label), color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                },
                                onClick = { onRowClick(row, state) },
                            )
                        }
                        else -> Preference(
                            enabled = row.enabled && when (row.kind) {
                                RowKind.EXPORT -> service != null && !exporting
                                else -> true
                            },
                            title = { Text(stringResource(row.title)) },
                            summary = {
                                Text(
                                    row.summary,
                                    color = if (row.error) MaterialTheme.colorScheme.error else Color.Unspecified,
                                )
                            },
                            onClick = { onRowClick(row, state) },
                        )
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbar,
            // Edge to edge: keep the snackbar above the navigation bar.
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
        )
    }

    passwordFrom?.let { from ->
        BackupPasswordDialog(
            model = PasswordDialogModel.of(state?.passwordSet ?: false, from),
            onSave = {
                PasswordDialogActions.save(context, prefs, it, from, Clock.SYSTEM)
                passwordFrom = null
                reload++
            },
            onRemove = {
                PasswordDialogActions.remove(prefs)
                passwordFrom = null
                reload++
            },
            onDismiss = { passwordFrom = null },
        )
    }

    pathDialog?.let { dialog ->
        val folder = dialog == PathDialog.FOLDER
        PathEditDialog(
            title = stringResource(
                if (folder) R.string.fork_backup_folder_title else R.string.fork_backup_export_file_title),
            label = stringResource(
                if (folder) R.string.fork_backup_folder_label else R.string.fork_backup_export_file_label),
            initial = (if (folder) state?.relFolder else state?.exportRelPath) ?: "",
            onSave = { value ->
                if (folder) {
                    prefs.edit().putString(AutoBackupPrefs.KEY_REL_FOLDER, value).apply()
                    if (AutoBackupPrefs.lastFailure(prefs)?.reason ==
                        AutoBackupPrefs.FailureReason.FOLDER_NOT_WRITABLE
                    ) {
                        AutoBackupScheduler.backupAfterFix(
                            context, Clock.SYSTEM, PermissionUtil.haveStoragePermission(context))
                    }
                } else {
                    prefs.edit().putString(Constants.PREF_BACKUP_REL_PATH_TO_ZIP, value).apply()
                }
                pathDialog = null
                reload++
            },
            onDismiss = { pathDialog = null },
        )
    }

    replaceExportAt?.let { existing ->
        AlertDialog(
            onDismissRequest = { replaceExportAt = null },
            title = { Text(stringResource(R.string.fork_backup_export_confirm_title)) },
            text = { Text(ExportConfirm.body(res, existing)) },
            confirmButton = {
                TextButton(onClick = { confirmExport() }) {
                    Text(stringResource(R.string.fork_backup_export_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { replaceExportAt = null }) {
                    Text(stringResource(R.string.fork_action_cancel))
                }
            },
        )
    }

    pendingRestore?.let { p ->
        RestoreConfirmDialog(
            model = RestoreConfirmModel.of(res, p.timeMillis, p.needsPassword, p.passwordSet),
            wrongPassword = wrongPassword,
            busy = restoring,
            onRestore = { restoreFromFile(p, it) },
            onDismiss = { pendingRestore = null; wrongPassword = false },
        )
    }
}

/** A text-field dialog for a path in internal storage. */
@Composable
private fun PathEditDialog(
    title: String,
    label: String,
    initial: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text.trim()) }) {
                Text(stringResource(R.string.fork_action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.fork_action_cancel))
            }
        },
    )
}
