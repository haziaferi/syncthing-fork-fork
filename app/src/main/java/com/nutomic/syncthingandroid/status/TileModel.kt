package com.nutomic.syncthingandroid.status

import android.content.res.Resources
import android.os.Build
import android.service.quicksettings.Tile
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import com.nutomic.syncthingandroid.runstate.RunState
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.runstate.StateButtons

/**
 * What the Quick Settings tile shows and does (SPEC:ui-design:R25). [state] is a
 * `Tile.STATE_*` value. A tap performs [action], or opens the app on Status when [opensApp].
 */
data class TileModel(
    val label: String,
    val subtitle: String?,
    val state: Int,
    @DrawableRes val icon: Int,
    val action: StateAction?,
    val opensApp: Boolean,
)

@RequiresApi(Build.VERSION_CODES.N)
object TileModels {

    /**
     * The tile for [s]: the glance word (SPEC:ui-design:R20) as its label and the state button's
     * label as its subtitle. With the app exited it reads "Syncthing", "Not running".
     */
    @JvmStatic
    fun of(res: Resources, s: RunSnapshot): TileModel {
        if (!s.serviceRunning) {
            return TileModel(
                label = res.getString(R.string.fork_tile_app_label),
                subtitle = res.getString(R.string.fork_tile_not_running),
                state = Tile.STATE_INACTIVE,
                // The tile's own icon, as the manifest declares it.
                icon = R.drawable.fork_ic_state_running,
                action = null,
                opensApp = true,
            )
        }
        val label = res.getString(s.state.glanceWord)
        val button = StateButtons.buttonFor(s.state)
        val subtitle = button?.let { res.getString(it.label) }
        return when (s.state) {
            RunState.RUNNING ->
                TileModel(label, subtitle, Tile.STATE_ACTIVE, R.drawable.fork_ic_state_running, button, false)
            RunState.SYNCING ->
                TileModel(label, subtitle, Tile.STATE_ACTIVE, R.drawable.fork_ic_state_syncing, button, false)
            RunState.RUNNING_ANYWAY ->
                TileModel(label, subtitle, Tile.STATE_ACTIVE, R.drawable.fork_ic_state_forced, button, false)
            RunState.PAUSED_BY_RULES ->
                TileModel(label, subtitle, Tile.STATE_INACTIVE, R.drawable.fork_ic_state_paused, button, false)
            RunState.PAUSED_BY_YOU ->
                TileModel(label, subtitle, Tile.STATE_INACTIVE, R.drawable.fork_ic_state_forced, button, false)
            RunState.STARTING ->
                TileModel(label, null, Tile.STATE_UNAVAILABLE, R.drawable.fork_ic_state_starting, null, false)
            // The button's "Open" opens the app on Status; nothing is stored.
            RunState.STOPPED ->
                TileModel(label, subtitle, Tile.STATE_INACTIVE, R.drawable.fork_ic_state_fault, null, true)
        }
    }
}
