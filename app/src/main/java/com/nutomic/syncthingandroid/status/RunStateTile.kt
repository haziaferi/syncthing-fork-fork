package com.nutomic.syncthingandroid.status

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import com.nutomic.syncthingandroid.activities.MainActivity
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import com.nutomic.syncthingandroid.runstate.RunState
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.runstate.StateButtons
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The Quick Settings tile: it shows the run state's glance word and performs the state button
 * (SPEC:ui-design:R25). It replaces upstream's Force tile in the manifest.
 */
@RequiresApi(Build.VERSION_CODES.N)
class RunStateTile : TileService() {

    private val listener: (RunSnapshot) -> Unit = { draw(it) }

    override fun onStartListening() {
        super.onStartListening()
        installRefresh(applicationContext)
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
        val model = TileModels.of(resources, LiveRunState.current())
        val action = model.action
        if (action != null) {
            StateButtons.perform(action, this)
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

    // Below API 34 the PendingIntent overload does not exist, so the Intent one is the only one.
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openStatus() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(StateActionReceiver.pendingIntent(this, StateAction.OPEN_STATUS))
        } else {
            val intent = Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_STATUS, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    companion object {
        private val refreshInstalled = AtomicBoolean(false)

        /** What the tile last showed, as (serviceRunning, state); main thread only. */
        private var lastShown: Pair<Boolean, RunState>? = null

        /**
         * From the tile's first bind in this process on, a [LiveRunState] change that alters
         * the tile asks the system to redraw it, so it is current while the panel is closed.
         * Sync progress and new decisions alone do not change the tile, so they bind nothing.
         */
        private fun installRefresh(context: Context) {
            if (!refreshInstalled.compareAndSet(false, true)) {
                return
            }
            lastShown = shownOf(LiveRunState.current())
            LiveRunState.addListener { s ->
                val shown = shownOf(s)
                if (shown != lastShown) {
                    lastShown = shown
                    requestRefresh(context)
                }
            }
        }

        private fun shownOf(s: RunSnapshot) = Pair(s.serviceRunning, s.state)

        /** Asks the system to bind the tile and redraw it. API 24 and later, as the class. */
        @JvmStatic
        fun requestRefresh(context: Context) {
            requestListeningState(context, ComponentName(context, RunStateTile::class.java))
        }
    }
}
