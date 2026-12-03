package com.nutomic.syncthingandroid.status

import android.appwidget.AppWidgetManager
import android.content.ComponentCallbacks
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.core.os.ConfigurationCompat
import androidx.preference.PreferenceManager
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.theme.UiPrefs

/**
 * Keeps the home-screen widget (SPEC:ui-design:R26) and the launcher shortcuts
 * (SPEC:ui-design:R27) current for this process. [install] runs
 * once, from SyncthingApp. Everything here runs on the main thread.
 */
object GlanceSurfaces {

    private const val TAG = "GlanceSurfaces"

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    /** What the widget last showed through the run-state listener. */
    private var lastDrawn: WidgetModel? = null

    /** The night bits, locales and text size of the configuration the widget was last drawn for. */
    private var lastConfig: Triple<Int, String, Float>? = null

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
        lastConfig = shownOf(app.resources.configuration)

        // Redraws are posted: the run-state listener can be called while SyncthingService holds
        // its state lock, and drawing calls into the system and builds colour schemes.
        val redraw = Runnable { redraw(app) }

        // A burst of snapshots (sync progress) redraws only when what the widget shows changes.
        val runState: (RunSnapshot) -> Unit = { s ->
            val model = WidgetModels.of(app.resources, s)
            if (model != lastDrawn) {
                lastDrawn = model
                mainHandler.post(redraw)
            }
        }
        LiveRunState.addListener(runState)

        // Posted like the redraws: publishing calls into the system.
        val shortcuts = Runnable { publishShortcuts(app) }

        // The wallpaper colour choice changes the widget's colours (SPEC:ui-design:R04); the
        // force choice changes which run-state shortcuts show (SPEC:ui-design:R27).
        val prefs = PreferenceManager.getDefaultSharedPreferences(app)
        val pref = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                UiPrefs.KEY_USE_WALLPAPER_COLOURS -> mainHandler.post(redraw)
                Constants.PREF_BTNSTATE_FORCE_START_STOP -> mainHandler.post(shortcuts)
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(pref)

        // A dark mode, language or text size switch redraws: the text size moves the 4 x 1
        // switch (SPEC:ui-design:R26). A language switch also republishes the shortcuts, whose
        // labels are fixed when published (an unchanged set is not republished).
        val config = object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                val shown = shownOf(newConfig)
                if (shown != lastConfig) {
                    lastConfig = shown
                    mainHandler.post(redraw)
                    mainHandler.post(shortcuts)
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
            mainHandler.removeCallbacks(redraw)
            mainHandler.removeCallbacks(shortcuts)
        }

        // A widget drawn by a process that has since died shows that process's last state.
        mainHandler.post(redraw)
        mainHandler.post(shortcuts)
    }

    /** Publishes the launcher shortcuts for the stored force choice. */
    private fun publishShortcuts(context: Context) {
        try {
            RunShortcuts.update(context)
        } catch (e: RuntimeException) {
            // The shortcut service throws while the user is locked; the next force change or
            // process start publishes again.
            Log.w(TAG, "Could not update the shortcuts", e)
        }
    }

    /** Draws the current run state on every widget of this app. */
    private fun redraw(context: Context) {
        try {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, RunStateWidget::class.java))
            if (ids == null || ids.isEmpty()) {
                return
            }
            drawsForTest?.invoke(ids)
            RunStateWidget.draw(context, manager, ids)
        } catch (e: RuntimeException) {
            // The widget service can fail or be gone; the next change draws again.
            Log.w(TAG, "Could not update the widget", e)
        }
    }

    private fun shownOf(config: Configuration): Triple<Int, String, Float> = Triple(
        config.uiMode and Configuration.UI_MODE_NIGHT_MASK,
        ConfigurationCompat.getLocales(config).toLanguageTags(),
        config.fontScale,
    )

    @VisibleForTesting
    internal fun resetForTest() {
        uninstall?.invoke()
        uninstall = null
        lastDrawn = null
        lastConfig = null
        drawsForTest = null
    }
}
