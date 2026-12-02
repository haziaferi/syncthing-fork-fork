package com.nutomic.syncthingandroid.runstate

import com.nutomic.syncthingandroid.service.RunConditionEvaluator

/**
 * What every surface shows about Syncthing's run status at one moment (SPEC:ui-design:R20).
 *
 * [serviceRunning] is false when no SyncthingService exists (the app exited); [state] is then
 * [RunState.STOPPED], but surfaces show "Not running". [syncCompletion] is -1 with no device
 * connected, 100 up to date, 0 to 99 syncing.
 */
data class RunSnapshot(
    val serviceRunning: Boolean,
    val state: RunState,
    val decision: RunConditionEvaluator.Decision?,
    val syncCompletion: Int,
    val onlineDevices: Int,
)
