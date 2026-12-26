package com.nutomic.syncthingandroid.status

import android.view.View
import android.widget.ImageView
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import kotlinx.coroutines.launch

/**
 * The run state on the main screen's toolbar: the state's own icon in the toolbar's icon colour,
 * with its word for TalkBack (SPEC:ui-design:R06). The state's role colour is left out: on a bar
 * filled with primary it would have about 1.1:1 (SPEC:ui-design:R36). It replaces upstream's three coloured dots,
 * which had no name and could not be seen on the night toolbar.
 */
object ToolbarRunState {

    /** Follows the live state for as long as [activity] is visible. */
    @JvmStatic
    fun follow(activity: ComponentActivity, view: ImageView) {
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                LiveRunState.snapshot.collect { show(view, it) }
            }
        }
    }

    internal fun show(view: ImageView, s: RunSnapshot) {
        val res = view.resources
        view.setImageResource(WidgetModels.of(res, s).icon)
        view.contentDescription = res.getString(if (s.serviceRunning) s.state.word else R.string.fork_tile_not_running)
        view.visibility = View.VISIBLE
    }
}
