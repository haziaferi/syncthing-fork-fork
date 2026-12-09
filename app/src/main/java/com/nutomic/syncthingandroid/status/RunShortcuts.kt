package com.nutomic.syncthingandroid.status

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.annotation.VisibleForTesting
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.preference.PreferenceManager
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.service.Constants

/**
 * The launcher shortcuts (SPEC:ui-design:R27): two run-state shortcuts that follow the stored
 * force choice, then "Show device ID" and "Add device". [ShortcutActivity] runs them.
 */
object RunShortcuts {

    private const val TAG = "RunShortcuts"

    /** String extra of a shortcut's intent: the shortcut's id. */
    const val EXTRA_SHORTCUT = "shortcut"

    /** Called on each publish; tests count publishes with it. */
    @VisibleForTesting
    internal var publishesForTest: (() -> Unit)? = null

    const val ID_DEVICE_ID = "device_id"
    const val ID_ADD_DEVICE = "add_device"
    private const val STATE_PREFIX = "state_"

    /**
     * The run-state shortcuts for the stored force choice, always two. The forced states are
     * exactly the force choices, so this also holds while the app is exited.
     */
    @JvmStatic
    fun forForce(force: Int): List<StateAction> = when (force) {
        Constants.BTNSTATE_FORCE_START -> listOf(StateAction.PAUSE, StateAction.FOLLOW_RULES)
        Constants.BTNSTATE_FORCE_STOP -> listOf(StateAction.RUN_ANYWAY, StateAction.FOLLOW_RULES)
        else -> listOf(StateAction.RUN_ANYWAY, StateAction.PAUSE)
    }

    /** Publishes the four shortcuts as the dynamic shortcuts; none on TV (SPEC:ui-design:R37). */
    @JvmStatic
    fun update(context: Context) {
        val app = context.applicationContext
        if (app.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)) {
            return
        }
        val force = PreferenceManager.getDefaultSharedPreferences(app)
            .getInt(Constants.PREF_BTNSTATE_FORCE_START_STOP, Constants.BTNSTATE_NO_FORCE_START_STOP)
        val entries = forForce(force).map { Entry(stateId(it), shortOf(it), it.label, iconOf(it)) } + listOf(
            Entry(
                ID_DEVICE_ID, R.string.fork_shortcut_short_device_id,
                R.string.fork_shortcut_show_device_id, R.drawable.fork_ic_shortcut_device_id_icon,
            ),
            Entry(
                ID_ADD_DEVICE, R.string.fork_shortcut_short_add_device,
                R.string.fork_shortcut_add_device, R.drawable.fork_ic_shortcut_add_device_icon,
            ),
        )
        // Republishing uses up the background rate limit: only when ids or labels change.
        val shown = entries.map { Triple(it.id, app.getString(it.short), app.getString(it.long)) }
        val current = ShortcutManagerCompat.getDynamicShortcuts(app).sortedBy { it.rank }
            .map { Triple(it.id, it.shortLabel.toString(), it.longLabel?.toString()) }
        if (current == shown) {
            return
        }
        publishesForTest?.invoke()
        val shortcuts = entries.mapIndexed { rank, entry -> shortcut(app, entry, rank) }
        if (!ShortcutManagerCompat.setDynamicShortcuts(app, shortcuts)) {
            // Rate limited; the next force change, language change or process start tries again.
            Log.w(TAG, "The launcher shortcuts were not updated (rate limited)")
        }
    }

    /** The run-state action a shortcut id names, or null when it names none. */
    @JvmStatic
    fun actionOf(id: String?): StateAction? =
        listOf(StateAction.PAUSE, StateAction.RUN_ANYWAY, StateAction.FOLLOW_RULES)
            .firstOrNull { stateId(it) == id }

    /** The shortcut id that names [action], which [actionOf] reads back. */
    @JvmStatic
    fun idOf(action: StateAction): String = stateId(action)

    private fun stateId(action: StateAction) = STATE_PREFIX + action.name

    @DrawableRes
    private fun iconOf(action: StateAction): Int = when (action) {
        StateAction.PAUSE -> R.drawable.fork_ic_shortcut_pause_icon
        StateAction.FOLLOW_RULES -> R.drawable.fork_ic_shortcut_follow_rules_icon
        StateAction.RUN_ANYWAY -> R.drawable.fork_ic_shortcut_run_anyway_icon
        StateAction.OPEN_STATUS -> error("forForce never gives OPEN_STATUS")
    }

    /** The launcher's short label; [StateAction.label] is the long one. */
    @StringRes
    private fun shortOf(action: StateAction): Int = when (action) {
        StateAction.PAUSE -> R.string.fork_shortcut_short_pause
        StateAction.FOLLOW_RULES -> R.string.fork_shortcut_short_follow_rules
        StateAction.RUN_ANYWAY -> R.string.fork_shortcut_short_run_anyway
        StateAction.OPEN_STATUS -> error("forForce never gives OPEN_STATUS")
    }

    /** One shortcut: launchers cut [short] past about 10 characters and show [long] where it fits. */
    private data class Entry(
        val id: String,
        @StringRes val short: Int,
        @StringRes val long: Int,
        @DrawableRes val icon: Int,
    )

    private fun shortcut(context: Context, entry: Entry, rank: Int): ShortcutInfoCompat {
        val intent = Intent(context, ShortcutActivity::class.java)
            .setAction(context.packageName + ".SHORTCUT")
            .putExtra(EXTRA_SHORTCUT, entry.id)
        return ShortcutInfoCompat.Builder(context, entry.id)
            .setShortLabel(context.getString(entry.short))
            .setLongLabel(context.getString(entry.long))
            .setIcon(IconCompat.createWithResource(context, entry.icon))
            .setIntent(intent)
            .setRank(rank)
            .build()
    }
}
