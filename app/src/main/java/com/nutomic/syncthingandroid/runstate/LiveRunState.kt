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

    private val _evaluations = MutableStateFlow(0)

    /**
     * Counts the monitor's evaluations, including those whose outcome [snapshot] keeps as the same.
     * A folder's or device's own conditions can change with them (its Wi-Fi list, charging), so
     * R43's object card reads them again on each.
     */
    val evaluations: StateFlow<Int> = _evaluations.asStateFlow()

    /** The service's state, or null while no SyncthingService exists. */
    private var serviceState: SyncthingService.State? = null
    private var force = Constants.BTNSTATE_NO_FORCE_START_STOP
    private var decision: Decision? = null
    private var completion = -1
    private var onlineDevices = 0

    /**
     * Set by a fault (a native crash, a config that cannot be read, the web GUI port taken), which
     * the service leaves for DISABLED at once. Kept until Syncthing starts again, so DISABLED then
     * reads Stopped rather than Paused. It outlives the service.
     */
    private var fault = false

    /** The last snapshot listeners got; read and written on the main thread only. */
    private var delivered = INITIAL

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
        when (state) {
            SyncthingService.State.ERROR -> fault = true
            SyncthingService.State.STARTING, SyncthingService.State.ACTIVE -> fault = false
            else -> Unit
        }
        if (state != SyncthingService.State.ACTIVE) {
            // Syncthing is not running, so no device is connected and a new REST API
            // reports completion afresh.
            completion = -1
            onlineDevices = 0
        }
    }

    /** Syncthing failed and is not running; it reads Stopped until it starts again. */
    @JvmStatic
    fun onFault() = update {
        fault = true
    }

    /**
     * The user chose Exit. A fault is forgotten: one that persists comes back when Syncthing next
     * starts, and until then the rules' own word is the truthful one.
     */
    @JvmStatic
    fun onUserExit() = update {
        fault = false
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
        _evaluations.value += 1
        val old = this.decision
        if (old == null || !sameOutcome(old, decision)) {
            this.decision = decision
        }
    }

    @JvmStatic
    fun onCompletion(completion: Int, onlineDevices: Int) = update {
        if (serviceState != null) {
            this.completion = completion
            this.onlineDevices = onlineDevices
        }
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
            fault = false
            _snapshot.value = INITIAL
        }
        delivered = INITIAL
        listeners.clear()
    }

    /** Decision has no equals; two decisions that show the same are kept as one. */
    private fun sameOutcome(a: Decision, b: Decision): Boolean =
        a.shouldRun == b.shouldRun &&
            a.reasons == b.reasons &&
            a.onMobileData == b.onMobileData &&
            a.wifiListInUse == b.wifiListInUse &&
            a.onEthernet == b.onEthernet &&
            a.minutesSinceLastRun == b.minutesSinceLastRun

    private fun stateOf(service: SyncthingService.State?): RunState = when {
        service == null -> RunState.STOPPED
        fault && (service == SyncthingService.State.DISABLED || service == SyncthingService.State.INIT) ->
            // "Pause" wins over the fault: Syncthing is stopped, as chosen (SPEC:ui-design:R25).
            // "Run anyway" does not: it reads Stopped until Syncthing starts again (R20).
            if (force == Constants.BTNSTATE_FORCE_STOP) RunState.PAUSED_BY_YOU else RunState.STOPPED
        else -> RunState.of(service, force, completion)
    }

    private inline fun update(change: () -> Unit) {
        synchronized(this) {
            change()
            val service = serviceState
            val next = RunSnapshot(
                serviceRunning = service != null,
                state = stateOf(service),
                decision = decision,
                syncCompletion = completion,
                onlineDevices = onlineDevices,
            )
            if (next == _snapshot.value) {
                return
            }
            _snapshot.value = next
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            deliver()
        } else {
            mainHandler.post { deliver() }
        }
    }

    /** Gives listeners the snapshot as it is now, unless they already have it. Main thread. */
    private fun deliver() {
        val now = _snapshot.value
        if (now == delivered) {
            return
        }
        delivered = now
        for (l in listeners) {
            l(now)
        }
    }
}
