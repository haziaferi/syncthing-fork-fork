package com.nutomic.syncthingandroid.settings

import androidx.annotation.StringRes
import com.nutomic.syncthingandroid.R

/** The Settings root entries, in the order the screen draws them (ui-design R15). */
enum class RootEntry(
    @StringRes val title: Int,
    @StringRes val summary: Int,
) {
    RUN_CONDITIONS(R.string.fork_settings_run_conditions_title, R.string.fork_settings_run_conditions_summary),
    BACKUP(R.string.fork_settings_backup_title, R.string.fork_settings_backup_summary),
    USER_INTERFACE(R.string.fork_settings_ui_title, R.string.fork_settings_ui_summary),
    BEHAVIOUR(R.string.category_behaviour, R.string.fork_settings_behaviour_summary),
    SYNCTHING_OPTIONS(R.string.fork_settings_syncthing_options_title, R.string.fork_settings_syncthing_options_summary),
    TROUBLESHOOTING(R.string.category_debug, R.string.fork_settings_troubleshooting_summary),
    EXPERIMENTAL(R.string.category_experimental, R.string.fork_settings_experimental_summary),
    ABOUT(R.string.category_about, R.string.fork_settings_about_summary),
}

/** The summary to show for this entry; Syncthing options needs the service running. */
@StringRes
fun RootEntry.summary(serviceRunning: Boolean): Int =
    if (this == RootEntry.SYNCTHING_OPTIONS && !serviceRunning) {
        R.string.fork_settings_needs_syncthing
    } else {
        summary
    }
