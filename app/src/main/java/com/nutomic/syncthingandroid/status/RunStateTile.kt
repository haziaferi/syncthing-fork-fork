package com.nutomic.syncthingandroid.status

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.nutomic.syncthingandroid.activities.MainActivity
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.runstate.StateButtons

/**
 * The Quick Settings tile: it shows the run state's glance word and performs the state button
 * (SPEC:ui-design:R25). It replaces upstream's Force tile in the manifest.
 *
 * It redraws whenever the system binds it, which happens each time the Quick Settings panel
 * opens, so it never needs a refresh while the panel is closed. (requestListeningState would
 * do nothing here: it works only for tiles declared active, and the system binds an active
 * tile only on request or on a click, not when the panel opens.)
 */
@RequiresApi(Build.VERSION_CODES.N)
class RunStateTile : TileService() {

    private val listener: (RunSnapshot) -> Unit = { draw(it) }

    override fun onStartListening() {
        super.onStartListening()
        LiveRunState.addListener(listener)
        draw(LiveRunState.current())
    }

    override fun onStopListening() {
        LiveRunState.removeListener(listener)
        super.onStopListening()
    }

    override fun onDestroy() {
        LiveRunState.removeListener(listener)
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        // The tile can be tapped on a locked phone: unlock first, as the notification's buttons
        // do (SPEC:ui-design:R24, R25). The state is read again once unlocked.
        if (isLocked) {
            unlockAndRun { act() }
        } else {
            act()
        }
    }

    private fun act() {
        val s = LiveRunState.current()
        val model = TileModels.of(resources, s)
        val action = model.action
        if (action != null) {
            StateButtons.perform(action, this)
        } else if (!s.serviceRunning) {
            open(StateActionReceiver.launchPendingIntent(this), StateActionReceiver.launchIntent(this))
        } else if (model.opensApp) {
            openStatus()
        }
    }

    private fun draw(s: RunSnapshot) {
        val tile = qsTile ?: return
        val model = TileModels.of(resources, s)
        tile.label = model.label
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = model.subtitle
        }
        tile.state = model.state
        tile.icon = Icon.createWithResource(this, model.icon)
        tile.updateTile()
    }

    private fun openStatus() = open(
        StateActionReceiver.pendingIntent(this, StateAction.OPEN_STATUS),
        Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_OPEN_STATUS, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    // Below API 34 the PendingIntent overload does not exist, so the Intent one is the only one.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun open(pending: PendingIntent, intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
