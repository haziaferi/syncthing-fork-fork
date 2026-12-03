package com.nutomic.syncthingandroid.status

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.annotation.VisibleForTesting
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.activities.MainActivity
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.StateAction

/**
 * The home-screen widget (SPEC:ui-design:R26): the run state's icon, glance word and one line,
 * and the state button. [WidgetModels] decides what it shows; this class only draws it.
 */
class RunStateWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        draw(context, manager, ids)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        draw(context, manager, intArrayOf(id))
    }

    companion object {
        /** Past the notification's and the state button's request codes (StateActionReceiver). */
        private const val REQUEST_OPEN_APP = 10

        /** Draws the current run state on the widgets [ids]. */
        @JvmStatic
        fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
            if (ids.isEmpty()) {
                return
            }
            val model = WidgetModels.of(context.resources, LiveRunState.current())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                // The system picks the layout that fits the widget's size.
                val views = RemoteViews(
                    mapOf(
                        SizeF(110f, 40f) to views(context, model, wide = false),
                        SizeF(WidgetLayouts.WIDE_MIN_DP.toFloat(), 40f) to views(context, model, wide = true),
                    ),
                )
                manager.updateAppWidget(ids, views)
            } else {
                for (id in ids) {
                    val minWidth = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
                    manager.updateAppWidget(id, views(context, model, WidgetLayouts.isWide(minWidth)))
                }
            }
        }

        /** One layout of the widget for [model]: 4 x 1 when [wide], else 2 x 1. */
        @JvmStatic
        fun views(context: Context, model: WidgetModel, wide: Boolean): RemoteViews {
            val views = RemoteViews(
                context.packageName,
                if (wide) R.layout.fork_widget_wide else R.layout.fork_widget_narrow,
            )
            views.setTextViewText(R.id.fork_widget_word, model.word)
            if (model.line == null) {
                views.setViewVisibility(R.id.fork_widget_line, View.GONE)
            } else {
                views.setTextViewText(R.id.fork_widget_line, model.line)
                views.setViewVisibility(R.id.fork_widget_line, View.VISIBLE)
            }
            views.setImageViewResource(R.id.fork_widget_icon, model.icon)
            // TalkBack reads the word (SPEC:ui-design:R06).
            views.setContentDescription(R.id.fork_widget_icon, model.word)

            val button = if (wide) R.id.fork_widget_button else R.id.fork_widget_button_icon
            val action = model.action
            if (action == null) {
                views.setViewVisibility(button, View.GONE)
            } else {
                val label = context.getString(action.label)
                if (wide) {
                    views.setTextViewText(button, label)
                } else {
                    views.setImageViewResource(button, actionIcon(action))
                    views.setContentDescription(button, label)
                }
                views.setOnClickPendingIntent(button, StateActionReceiver.pendingIntent(context, action))
                views.setViewVisibility(button, View.VISIBLE)
            }
            views.setOnClickPendingIntent(R.id.fork_widget_text, textIntent(context, model))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setColours(views, context, model, button, wide)
            } else {
                // The layout's night-qualified colours draw the rest; the icon takes its role colour.
                views.setInt(R.id.fork_widget_icon, "setColorFilter", context.getColor(colourOf(model.tint)))
            }
            return views
        }

        /** The icon on the 2 x 1 widget's button for [action]. */
        @VisibleForTesting
        @DrawableRes
        internal fun actionIcon(action: StateAction): Int = when (action) {
            StateAction.PAUSE -> R.drawable.fork_ic_shortcut_pause
            StateAction.RUN_ANYWAY -> R.drawable.fork_ic_shortcut_run_anyway
            StateAction.FOLLOW_RULES -> R.drawable.fork_ic_shortcut_follow_rules
            StateAction.OPEN_STATUS -> R.drawable.fork_ic_widget_open
        }

        @ColorRes
        private fun colourOf(tint: WidgetTint): Int = when (tint) {
            WidgetTint.PRIMARY -> R.color.fork_widget_primary
            WidgetTint.MUTED -> R.color.fork_widget_on_surface_variant
            WidgetTint.ERROR -> R.color.fork_widget_error
        }

        /** Status, or with the app exited the app itself (SPEC:ui-design:R25). */
        private fun textIntent(context: Context, model: WidgetModel): PendingIntent {
            if (!model.opensApp) {
                return StateActionReceiver.pendingIntent(context, StateAction.OPEN_STATUS)
            }
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent(context, MainActivity::class.java)
            return PendingIntent.getActivity(
                context, REQUEST_OPEN_APP, launch,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }

        /**
         * Light and dark colours from the app's colour choice (SPEC:ui-design:R04); the system
         * swaps them when dark mode changes, without a redraw.
         */
        @RequiresApi(Build.VERSION_CODES.S)
        private fun setColours(views: RemoteViews, context: Context, model: WidgetModel, button: Int, wide: Boolean) {
            val light = WidgetColours.palette(context, false)
            val dark = WidgetColours.palette(context, true)
            views.setColorStateList(
                R.id.fork_widget_root, "setBackgroundTintList",
                ColorStateList.valueOf(light.surface), ColorStateList.valueOf(dark.surface),
            )
            views.setColorInt(R.id.fork_widget_word, "setTextColor", light.onSurface, dark.onSurface)
            views.setColorInt(R.id.fork_widget_line, "setTextColor", light.onSurfaceVariant, dark.onSurfaceVariant)
            views.setColorStateList(
                R.id.fork_widget_icon, "setImageTintList",
                ColorStateList.valueOf(light.tint(model.tint)), ColorStateList.valueOf(dark.tint(model.tint)),
            )
            if (wide) {
                views.setColorInt(button, "setTextColor", light.primary, dark.primary)
            } else {
                views.setColorStateList(
                    button, "setImageTintList",
                    ColorStateList.valueOf(light.primary), ColorStateList.valueOf(dark.primary),
                )
            }
        }
    }
}
