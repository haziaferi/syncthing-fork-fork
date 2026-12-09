package com.nutomic.syncthingandroid.status

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.dp
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.service.RunConditionEvaluator
import com.nutomic.syncthingandroid.service.RunConditionMonitor
import com.nutomic.syncthingandroid.theme.ApplicationTheme

/**
 * R43's one-line card on a folder's or device's Run conditions screen, an XML activity
 * (SPEC:ui-design:R43). It is recomputed on each run-state snapshot and on [refresh], which the
 * screen calls after it saved a change.
 */
class ObjectRunStateCard(view: ComposeView, prefs: SharedPreferences, objectPrefixAndId: String) {

    private val changes = mutableIntStateOf(0)

    init {
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        view.setContent {
            ApplicationTheme(allowWallpaper = false) {
                val snapshot by LiveRunState.snapshot.collectAsState()
                val res = LocalResources.current
                val context = LocalContext.current
                val evaluations by LiveRunState.evaluations.collectAsState()
                val change = changes.intValue
                // Keyed on what the card shows and on each evaluation, which may change this object's
                // own conditions, but not on the whole snapshot: a sync-percentage step must not read
                // the device conditions again, which costs binder calls on this thread.
                val model = remember(snapshot.serviceRunning, snapshot.state, snapshot.decision, evaluations, change, res) {
                    RunStateCards.forObject(res, snapshot) {
                        RunConditionEvaluator.decideObject(prefs, RunConditionMonitor.read(context), objectPrefixAndId)
                    }
                }
                Box(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    RunStateCard(model, full = false, onAction = {}, onReasonAction = {})
                }
            }
        }
    }

    /** Recomputes the card after a condition changed. */
    fun refresh() {
        changes.intValue++
    }
}
