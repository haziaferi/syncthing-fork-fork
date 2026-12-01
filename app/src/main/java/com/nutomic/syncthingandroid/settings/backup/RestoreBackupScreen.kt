package com.nutomic.syncthingandroid.settings.backup

import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.EntryProviderScope
import androidx.preference.PreferenceManager
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.ui.BackupDates
import com.nutomic.syncthingandroid.backup.ui.ConfigResult
import com.nutomic.syncthingandroid.backup.ui.ConfigResults
import com.nutomic.syncthingandroid.backup.ui.RestoreConfirmModel
import com.nutomic.syncthingandroid.backup.ui.RestoreEntry
import com.nutomic.syncthingandroid.backup.ui.RestoreOutcome
import com.nutomic.syncthingandroid.backup.ui.RestoreSources
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.SyncthingService
import com.nutomic.syncthingandroid.settings.LocalServiceUpdateTick
import com.nutomic.syncthingandroid.settings.LocalSyncthingService
import com.nutomic.syncthingandroid.settings.SettingsRoute
import com.nutomic.syncthingandroid.settings.SettingsScaffold
import com.nutomic.syncthingandroid.util.LocalActivityScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

fun EntryProviderScope<SettingsRoute>.settingsRestoreBackupEntry() {
    entry<SettingsRoute.RestoreBackup> {
        RestoreBackupScreen()
    }
}

/** A backup the user chose, waiting for the confirmation. */
private data class PendingRestore(
    val zip: File,
    val timeMillis: Long,
    val needsPassword: Boolean,
    val passwordSet: Boolean,
    val fromExportFile: Boolean,
)

/**
 * Restores the export file when it is missing: no confirmation, just the failed result (spec R32).
 * Calling [SyncthingService.restoreConfigFrom] records the failure.
 */
internal suspend fun restoreMissingFile(service: SyncthingService, zip: File): ConfigResult =
    withContext(Dispatchers.IO) { service.restoreConfigFrom(zip, "") }

/** The restore list (spec ui-design R31): one row per automatic backup, then the confirmation. */
@Composable
fun RestoreBackupScreen() {
    val context = LocalContext.current
    val res = LocalResources.current
    val activity = LocalActivity.current
    val scope = LocalActivityScope.current
    val uiScope = rememberCoroutineScope()
    val service = LocalSyncthingService.current
    val tick = LocalServiceUpdateTick.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    val root = remember { Environment.getExternalStorageDirectory() }
    // Restoring is available while Syncthing runs (backup R17).
    val rowsEnabled = remember(service, tick) {
        RestoreSources.rowsEnabled(service != null && service.currentState == SyncthingService.State.ACTIVE)
    }

    val snackbar = remember { SnackbarHostState() }
    var reload by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf<List<RestoreEntry>?>(null) }
    var pending by remember { mutableStateOf<PendingRestore?>(null) }
    var wrongPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        entries = withContext(Dispatchers.IO) { RestoreSources.list(prefs, root) }
    }

    /**
     * Shows a restore's result. A failed restore from the export file carries its fix (spec R32);
     * the snackbar belongs to this screen, so it runs in the screen's scope.
     */
    fun showResult(result: ConfigResult, fromExportFile: Boolean) {
        uiScope.launch {
            val action = if (fromExportFile) {
                ConfigResults.snackbarAction(result)?.takeIf { it.opensAnotherScreen() }
            } else null
            val shown = snackbar.showSnackbar(
                message = RestoreOutcome.resultText(res, result, fromExportFile),
                actionLabel = action?.let { res.getString(it.label) },
                duration = if (action != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (shown == SnackbarResult.ActionPerformed && action != null) {
                openFixScreen(context, activity, action)
            }
        }
    }

    /** Works out whether the confirmation needs a password field, then opens it. */
    fun choose(zip: File, timeMillis: Long?, fromExportFile: Boolean) {
        if (!rowsEnabled) return
        scope.launch {
            if (fromExportFile && !zip.exists()) {
                val svc = service ?: return@launch
                showResult(restoreMissingFile(svc, zip), true)
                return@launch
            }
            val setPassword = prefs.getString(Constants.PREF_BACKUP_PASSWORD, "") ?: ""
            val (needs, time) = withContext(Dispatchers.IO) {
                val scratch = File(context.cacheDir, "restore-check-${System.nanoTime()}").apply { mkdirs() }
                try {
                    RestoreSources.needsPassword(zip, setPassword, scratch, fromExportFile) to (timeMillis ?: zip.lastModified())
                } finally {
                    scratch.deleteRecursively()
                }
            }
            wrongPassword = false
            pending = PendingRestore(zip, time, needs, setPassword.isNotEmpty(), fromExportFile)
        }
    }

    fun restore(p: PendingRestore, entered: String) {
        val svc = service ?: return
        if (busy) return
        busy = true
        scope.launch {
            val password = if (p.needsPassword) entered
            else prefs.getString(Constants.PREF_BACKUP_PASSWORD, "") ?: ""
            val result = try {
                withContext(Dispatchers.IO) { svc.restoreConfigFrom(p.zip, password) }
            } finally {
                busy = false
            }
            if (result == ConfigResult.WrongPassword) {
                // Show the field when none was shown, so the user can type the password.
                if (!p.needsPassword) pending = p.copy(needsPassword = true)
                wrongPassword = true
                return@launch
            }
            pending = null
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
                Toast.makeText(context, RestoreOutcome.resultText(res, result, p.fromExportFile),
                    Toast.LENGTH_LONG).show()
            } else {
                showResult(result, p.fromExportFile)
            }
        }
    }

    Box {
        SettingsScaffold(title = stringResource(R.string.fork_backup_restore_title)) {
            val list = entries
            if (list != null && list.isEmpty()) {
                val relFolder = AutoBackupPrefs.backupFolder(prefs, root).relativeTo(root).path
                item {
                    ListItem(headlineContent = { Text(RestoreSources.emptyText(res, relFolder)) })
                }
            }
            list?.forEach { entry ->
                item(key = entry.file.path) {
                    ListItem(
                        modifier = Modifier.clickable(enabled = rowsEnabled) {
                            choose(entry.file, entry.timeMillis, false)
                        },
                        headlineContent = { Text(BackupDates.dateTime(entry.timeMillis)) },
                        supportingContent = when {
                            !rowsEnabled -> { { Text(RestoreSources.disabledSummary(res)) } }
                            entry.newest -> { { Text(stringResource(R.string.fork_backup_restore_newest)) } }
                            else -> null
                        },
                    )
                }
            }
            if (list != null) {
                item {
                    ListItem(
                        modifier = Modifier.clickable(enabled = rowsEnabled) {
                            val zip = service?.backupZipFile ?: return@clickable
                            choose(zip, null, true)
                        },
                        headlineContent = { Text(stringResource(R.string.fork_backup_restore_from_file_title)) },
                        supportingContent = if (!rowsEnabled) {
                            { Text(RestoreSources.disabledSummary(res)) }
                        } else null,
                    )
                }
            }
        }
        SnackbarHost(
            hostState = snackbar,
            // Edge to edge: keep the snackbar above the navigation bar.
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp),
        )
    }

    pending?.let { p ->
        RestoreConfirmDialog(
            model = RestoreConfirmModel.of(res, p.timeMillis, p.needsPassword, p.passwordSet),
            wrongPassword = wrongPassword,
            busy = busy,
            onRestore = { restore(p, it) },
            onDismiss = { pending = null; wrongPassword = false },
        )
    }
}
