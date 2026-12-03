package com.nutomic.syncthingandroid.status

import android.appwidget.AppWidgetManager
import android.content.ComponentCallbacks
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.annotation.VisibleForTesting
import androidx.preference.PreferenceManager
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import com.nutomic.syncthingandroid.theme.UiPrefs

/**
 * Keeps the home-screen widget current for this process (SPEC:ui-design:R26). [install] runs
 * once, from SyncthingApp. Everything here runs on the main thread.
 */
object GlanceSurfaces {

    /** What the widget last showed through the run-state listener. */
    private var lastDrawn: WidgetModel? = null

    /** The night bits of the configuration the widget was last drawn for. */
    private var lastNight = 0

    /**
     * Removes what [install] added; null until it ran. It also keeps the listeners alive, as
     * SharedPreferences holds its listeners only weakly.
     */
    private var uninstall: (() -> Unit)? = null

    /** Called with the widget ids on each redraw; tests count redraws with it. */
    @VisibleForTesting
    internal var drawsForTest: ((IntArray) -> Unit)? = null

    @JvmStatic
    fun install(context: Context) {
        if (uninstall != null) {
            return
        }
        val app = context.applicationContext
        lastNight = nightOf(app.resources.configuration)

        // A burst of snapshots (sync progress) redraws only when what the widget shows changes.
        val runState: (RunSnapshot) -> Unit = { s ->
            val model = WidgetModels.of(app.resources, s)
            if (model != lastDrawn) {
                lastDrawn = model
                redraw(app)
            }
        }
        LiveRunState.addListener(runState)

        // The wallpaper colour choice changes the widget's colours (SPEC:ui-design:R04).
        val prefs = PreferenceManager.getDefaultSharedPreferences(app)
        val pref = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == UiPrefs.KEY_USE_WALLPAPER_COLOURS) {
                redraw(app)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(pref)

        // Below Android 12 the icon's colour is fixed when drawn, so a dark mode switch redraws.
        val config = object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                val night = nightOf(newConfig)
                if (night != lastNight) {
                    lastNight = night
                    redraw(app)
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = Unit
        }
        app.registerComponentCallbacks(config)

        uninstall = {
            LiveRunState.removeListener(runState)
            prefs.unregisterOnSharedPreferenceChangeListener(pref)
            app.unregisterComponentCallbacks(config)
        }
    }

    /** Draws the current run state on every widget of this app. */
    private fun redraw(context: Context) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val ids = manager.getAppWidgetIds(ComponentName(context, RunStateWidget::class.java))
        if (ids == null || ids.isEmpty()) {
            return
        }
        drawsForTest?.invoke(ids)
        RunStateWidget.draw(context, manager, ids)
    }

    private fun nightOf(config: Configuration): Int = config.uiMode and Configuration.UI_MODE_NIGHT_MASK

    @VisibleForTesting
    internal fun resetForTest() {
        uninstall?.invoke()
        uninstall = null
        lastDrawn = null
        drawsForTest = null
    }
}
