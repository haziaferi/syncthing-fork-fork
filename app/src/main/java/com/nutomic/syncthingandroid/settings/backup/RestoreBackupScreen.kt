package com.nutomic.syncthingandroid.settings.backup

import android.os.Environment
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.nutomic.syncthingandroid.backup.ui.RestoreSources
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.settings.LocalServiceUpdateTick
import com.nutomic.syncthingandroid.settings.LocalSyncthingService
import com.nutomic.syncthingandroid.settings.SettingsRoute
import com.nutomic.syncthingandroid.settings.SettingsScaffold
import com.nutomic.syncthingandroid.util.LocalActivityScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.zhanghai.compose.preference.LocalPreferenceFlow
import java.io.File

fun EntryProviderScope<SettingsRoute>.settingsRestoreBackupEntry() {
    entry<SettingsRoute.RestoreBackup> {
        RestoreBackupScreen()
    }
}

/** A backup the user chose, waiting for the confirmation. */
private class PendingRestore(
    val zip: File,
    val timeMillis: Long,
    val needsPassword: Boolean,
    val passwordSet: Boolean,
)

/** The restore list (spec ui-design R31): one row per automatic backup, then the confirmation. */
@Composable
fun RestoreBackupScreen() {
    val context = LocalContext.current
    val res = context.resources
    val scope = LocalActivityScope.current
    val service = LocalSyncthingService.current
    @Suppress("UNUSED_VARIABLE") val tick = LocalServiceUpdateTick.current
    val settingsPrefs = LocalPreferenceFlow.current
    val prefs = remember { PreferenceManager.getDefaultSharedPreferences(context) }
    val root = remember { Environment.getExternalStorageDirectory() }

    val snackbar = remember { SnackbarHostState() }
    var reload by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf<List<RestoreEntry>?>(null) }
    var pending by remember { mutableStateOf<PendingRestore?>(null) }
    var wrongPassword by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(reload) {
        entries = withContext(Dispatchers.IO) { RestoreSources.list(prefs, root) }
    }

    /** Works out whether the confirmation needs a password field, then opens it. */
    fun choose(zip: File, timeMillis: Long) {
        scope.launch {
            val setPassword = prefs.getString(Constants.PREF_BACKUP_PASSWORD, "") ?: ""
            val needs = withContext(Dispatchers.IO) {
                val scratch = File(context.cacheDir, "restore-check-${System.nanoTime()}").apply { mkdirs() }
                try {
                    RestoreSources.needsPassword(zip, setPassword, scratch)
                } finally {
                    scratch.deleteRecursively()
                }
            }
            wrongPassword = false
            pending = PendingRestore(zip, timeMillis, needs, setPassword.isNotEmpty())
        }
    }

    fun restore(p: PendingRestore, entered: String) {
        val svc = service ?: return
        busy = true
        scope.launch {
            val password = if (p.needsPassword) entered
            else prefs.getString(Constants.PREF_BACKUP_PASSWORD, "") ?: ""
            val result = withContext(Dispatchers.IO) { svc.restoreConfigFrom(p.zip, password) }
            busy = false
            when (result) {
                ConfigResult.WrongPassword -> wrongPassword = true
                else -> {
                    pending = null
                    wrongPassword = false
                    if (result == ConfigResult.Done) {
                        // apply theme from restored config, as the import does
                        val raw: Any? = settingsPrefs.value[Constants.PREF_APP_THEME]
                        val theme = when (raw) {
                            is Int -> raw
                            is String -> raw.toIntOrNull()
                            else -> null
                        } ?: AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                        AppCompatDelegate.setDefaultNightMode(theme)
                        svc.evaluateRunConditions()
                    }
                    reload++
                    snackbar.showSnackbar(ConfigResults.snackbar(res, result, false))
                }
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
                        modifier = Modifier.clickable(enabled = service != null) {
                            choose(entry.file, entry.timeMillis)
                        },
                        headlineContent = { Text(BackupDates.dateTime(entry.timeMillis)) },
                        supportingContent = if (entry.newest) {
                            { Text(stringResource(R.string.fork_backup_restore_newest)) }
                        } else null,
                    )
                }
            }
            if (list != null) {
                item {
                    ListItem(
                        modifier = Modifier.clickable(enabled = service != null) {
                            val zip = service?.backupZipFile ?: return@clickable
                            choose(zip, zip.lastModified())
                        },
                        headlineContent = { Text(stringResource(R.string.fork_backup_restore_from_file_title)) },
                    )
                }
            }
        }
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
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
