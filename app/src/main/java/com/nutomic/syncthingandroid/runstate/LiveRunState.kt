package com.nutomic.syncthingandroid.runstate

import android.os.Handler
import android.os.Looper
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Decision
import com.nutomic.syncthingandroid.service.SyncthingService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The one live run-state snapshot that the notification, the tile, Status and the Run
 * conditions screens read (SPEC:ui-design:R20, R43).
 *
 * The service, the run condition monitor and the REST API feed it; each input recomputes the
 * state with [RunState.of] and notifies only when the snapshot changed. Listeners are added and
 * removed on the main thread, and are called on it.
 */
object LiveRunState {

    private val INITIAL = RunSnapshot(
        serviceRunning = false,
        state = RunState.STOPPED,
        decision = null,
        syncCompletion = -1,
        onlineDevices = 0,
    )

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }
    private val listeners = CopyOnWriteArrayList<(RunSnapshot) -> Unit>()
    private val _snapshot = MutableStateFlow(INITIAL)

    val snapshot: StateFlow<RunSnapshot> = _snapshot.asStateFlow()

    /** The service's state, or null while no SyncthingService exists. */
    private var serviceState: SyncthingService.State? = null
    private var force = Constants.BTNSTATE_NO_FORCE_START_STOP
    private var decision: Decision? = null
    private var completion = -1
    private var onlineDevices = 0

    @JvmStatic
    fun current(): RunSnapshot = _snapshot.value

    @JvmStatic
    fun addListener(l: (RunSnapshot) -> Unit) {
        listeners.add(l)
    }

    @JvmStatic
    fun removeListener(l: (RunSnapshot) -> Unit) {
        listeners.remove(l)
    }

    @JvmStatic
    fun onServiceState(state: SyncthingService.State) = update {
        serviceState = state
        if (state != SyncthingService.State.ACTIVE) {
            // Syncthing is not running, so no device is connected and a new REST API
            // reports completion afresh.
            completion = -1
            onlineDevices = 0
        }
    }

    @JvmStatic
    fun onServiceGone() = update {
        serviceState = null
        decision = null
        completion = -1
        onlineDevices = 0
    }

    @JvmStatic
    fun onDecision(decision: Decision) = update {
        this.decision = decision
    }

    @JvmStatic
    fun onCompletion(completion: Int, onlineDevices: Int) = update {
        this.completion = completion
        this.onlineDevices = onlineDevices
    }

    @JvmStatic
    fun onForceChoice(force: Int) = update {
        this.force = force
    }

    internal fun resetForTest() {
        synchronized(this) {
            serviceState = null
            force = Constants.BTNSTATE_NO_FORCE_START_STOP
            decision = null
            completion = -1
            onlineDevices = 0
            _snapshot.value = INITIAL
        }
        listeners.clear()
    }

    private inline fun update(change: () -> Unit) {
        val changed: RunSnapshot
        synchronized(this) {
            change()
            val service = serviceState
            val next = RunSnapshot(
                serviceRunning = service != null,
                state = if (service == null) RunState.STOPPED else RunState.of(service, force, completion),
                decision = decision,
                syncCompletion = completion,
                onlineDevices = onlineDevices,
            )
            if (next == _snapshot.value) {
                return
            }
            _snapshot.value = next
            changed = next
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            notifyListeners(changed)
        } else {
            mainHandler.post { notifyListeners(changed) }
        }
    }

    private fun notifyListeners(snapshot: RunSnapshot) {
        for (l in listeners) {
            l(snapshot)
        }
    }
}
