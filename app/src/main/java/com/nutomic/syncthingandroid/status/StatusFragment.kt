package com.nutomic.syncthingandroid.status

import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.Fragment
import androidx.preference.PreferenceManager
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.activities.FolderActivity
import com.nutomic.syncthingandroid.activities.MainActivity
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.model.FolderStatus
import com.nutomic.syncthingandroid.model.SystemStatus
import com.nutomic.syncthingandroid.permissions.PermissionPrompt
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.runstate.StateButtons
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.SyncthingService
import com.nutomic.syncthingandroid.service.SyncthingService.OnServiceStateChangeListener
import com.nutomic.syncthingandroid.settings.SettingsActivity
import com.nutomic.syncthingandroid.settings.backup.openFixScreen
import com.nutomic.syncthingandroid.settings.backup.opensAnotherScreen
import com.nutomic.syncthingandroid.settings.backup.retryAfterStorageFix
import com.nutomic.syncthingandroid.theme.ApplicationTheme

/** The Status tab (spec ui-design R23, R34): run-state card, fault cards and details. */
class ForkStatusFragment : Fragment(), OnServiceStateChangeListener {

    private val serviceState = mutableStateOf<SyncthingService.State?>(null)
    private val backupCard = mutableStateOf<FaultCard?>(null)
    private val folderCards = mutableStateOf<List<FaultCard>>(emptyList())
    private val details = mutableStateOf<List<DetailRow>>(emptyList())

    private val handler = Handler(Looper.getMainLooper())
    private var resumed = false

    /** Whether the pager shows this tab; it keeps a neighbouring tab resumed while off screen. */
    private var shown = false

    /** The backup job writes its result while the tab is open. In a field, as the preferences hold it weakly. */
    private val backupListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key in AutoBackupPrefs.STATUS_KEYS) readBackup()
    }

    private val poll = object : Runnable {
        override fun run() {
            onPoll()
            handler.postDelayed(this, Constants.REST_UPDATE_INTERVAL)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = ComposeView(requireContext()).apply {
        setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)

        setContent {
            ApplicationTheme(allowWallpaper = false) {
                val snapshot by LiveRunState.snapshot.collectAsState()
                val res = LocalResources.current
                val active = serviceState.value == SyncthingService.State.ACTIVE
                val rows = details.value
                // Saved with the fragment, so the confirmation survives a rotation.
                var askRestart by rememberSaveable { mutableStateOf(false) }
                StatusScreen(
                    card = RunStateCards.of(res, snapshot),
                    faults = listOfNotNull(backupCard.value) + folderCards.value,
                    details = if (active && rows.isNotEmpty()) rows else null,
                    onAction = ::onStateAction,
                    onReasonAction = { label ->
                        if (label == R.string.fork_action_restart_app) askRestart = true
                        else onReasonAction(label)
                    },
                    onFault = ::onFault,
                )
                if (askRestart) RestartDialog(onDone = { askRestart = false })
            }
        }
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        val prefs = PreferenceManager.getDefaultSharedPreferences(requireContext())
        prefs.registerOnSharedPreferenceChangeListener(backupListener)
        readBackup()
        retryAfterStorageFix(requireContext(), prefs)
        updatePolling()
    }

    override fun onPause() {
        resumed = false
        PreferenceManager.getDefaultSharedPreferences(requireContext())
            .unregisterOnSharedPreferenceChangeListener(backupListener)
        updatePolling()
        super.onPause()
    }

    override fun onServiceStateChange(currentState: SyncthingService.State?) {
        serviceState.value = currentState
        if (currentState != SyncthingService.State.ACTIVE) {
            folderCards.value = emptyList()
            details.value = emptyList()
        }
        updatePolling()
    }

    override fun setMenuVisibility(menuVisible: Boolean) {
        super.setMenuVisibility(menuVisible)
        shown = menuVisible
        updatePolling()
    }

    /** Polls while the tab is resumed and on screen, and Syncthing is active. */
    private fun updatePolling() {
        handler.removeCallbacks(poll)
        if (resumed && shown && serviceState.value == SyncthingService.State.ACTIVE) handler.post(poll)
    }

    private fun readBackup() {
        val context = context ?: return
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        backupCard.value = BackupFault.card(
            context.resources,
            prefs.getLong(AutoBackupPrefs.KEY_LAST_SUCCESS, 0L),
            AutoBackupPrefs.lastFailure(prefs),
        )
    }

    private fun onPoll() {
        val activity = activity as? MainActivity ?: return
        if (activity.isFinishing) return
        val restApi = activity.api ?: return
        restApi.getSystemStatus(::onSystemStatus)
        if (restApi.isConfigLoaded) {
            val statuses = HashMap<String, FolderStatus>()
            val folders = restApi.folders
            folders.forEach { statuses[it.id] = restApi.getFolderStatus(it.id).key }
            folderCards.value = FolderFaults.cards(resources, folders, statuses::get)
        }
    }

    private fun onSystemStatus(status: SystemStatus) {
        val activity = activity as? MainActivity ?: return
        val restApi = activity.api ?: return
        if (serviceState.value != SyncthingService.State.ACTIVE) return
        val total = if (restApi.isConfigLoaded) restApi.totalConnectionStatistic else null
        val announceTotal = status.discoveryMethods
        val announceConnected = announceTotal - (status.discoveryErrors?.size ?: 0)
        details.value = StatusDetails.rows(
            resources,
            uptimeSeconds = status.uptime,
            memoryBytes = status.sys,
            inBytesPerSecond = (total?.inBits ?: 0) / 8,
            inTotal = total?.inBytesTotal ?: 0,
            outBytesPerSecond = (total?.outBits ?: 0) / 8,
            outTotal = total?.outBytesTotal ?: 0,
            announceConnected = announceConnected,
            announceTotal = announceTotal,
        )
    }

    private fun onStateAction(action: StateAction) {
        // OPEN_STATUS does nothing here: this is Status.
        StateButtons.perform(action, requireContext())
    }

    private fun onReasonAction(label: Int) {
        when (label) {
            R.string.fork_action_turn_on_location -> try {
                startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            } catch (e: ActivityNotFoundException) {
                Log.w(TAG, "No location settings screen", e)
            }
            R.string.fork_perm_open_settings ->
                startActivity(PermissionPrompt.appSettingsIntent(requireContext()))
        }
    }

    private fun onFault(action: FaultAction) {
        val context = requireContext()
        when (action) {
            is FaultAction.BackupFix ->
                if (action.fix.opensAnotherScreen()) {
                    openFixScreen(context, activity, action.fix)
                } else {
                    startActivity(Intent(context, SettingsActivity::class.java).apply {
                        putExtra(SettingsActivity.EXTRA_START_DESTINATION, "ImportExport")
                    })
                }
            is FaultAction.OpenFolder ->
                startActivity(Intent(context, FolderActivity::class.java).apply {
                    putExtra(FolderActivity.EXTRA_FOLDER_ID, action.folderId)
                })
        }
    }

    /** The drawer's restart: confirm, then ask the service to restart. */
    @Composable
    private fun RestartDialog(onDone: () -> Unit) {
        AlertDialog(
            onDismissRequest = onDone,
            title = { Text(stringResource(R.string.dialog_confirm_restart)) },
            confirmButton = {
                TextButton(onClick = {
                    val context = requireContext()
                    context.startService(Intent(context, SyncthingService::class.java).apply {
                        action = SyncthingService.ACTION_RESTART
                    })
                    onDone()
                }) { Text(stringResource(R.string.restart)) }
            },
            dismissButton = {
                TextButton(onClick = onDone) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    private companion object {
        const val TAG = "ForkStatusFragment"
    }
}
