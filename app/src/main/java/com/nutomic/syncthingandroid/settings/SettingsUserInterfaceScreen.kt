package com.nutomic.syncthingandroid.settings

import android.os.Build
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.navigation3.runtime.EntryProviderScope
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.ui.RestoreOutcome
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.theme.UiDensity
import com.nutomic.syncthingandroid.theme.UiPrefs
import com.nutomic.syncthingandroid.util.ConfigRouter
import com.nutomic.syncthingandroid.util.LocalActivityScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.zhanghai.compose.preference.ListPreference
import me.zhanghai.compose.preference.SwitchPreference
import me.zhanghai.compose.preference.rememberPreferenceState


private const val TAG = "SettingsUserInterfaceScreen"

fun EntryProviderScope<SettingsRoute>.settingsUserInterfaceEntry() {
    entry<SettingsRoute.UserInterface> {
        SettingsUserInterfaceScreen()
    }
}


@Composable
fun SettingsUserInterfaceScreen() {
    val context = LocalContext.current
    val scope = LocalActivityScope.current
    val stService = LocalSyncthingService.current

    val themeNames = stringArrayResource(R.array.app_theme_names)
    val themeValues = stringArrayResource(R.array.app_theme_values)

    // Read as Any?, as a restored theme can be of any type; the entry shown is the theme in use.
    var storedTheme by rememberPreferenceState<Any?>(Constants.PREF_APP_THEME, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM.toString())
    val theme = RestoreOutcome.themeModeOf(storedTheme).toString()
    val expertMode = rememberPreferenceState(Constants.PREF_EXPERT_MODE, false)
    val startInWebGui = rememberPreferenceState(Constants.PREF_START_INTO_WEB_GUI, false)
    val hideFromRecents = rememberPreferenceState(Constants.PREF_HIDE_FROM_RECENTS, false)
    // Read as Any? so a restored value of another type shows Standard (or off) instead of throwing.
    var storedDensity by rememberPreferenceState<Any?>(UiPrefs.KEY_UI_DENSITY, UiDensity.STANDARD.key)
    val density = UiPrefs.densityOf(storedDensity).key
    var storedWallpaperColours by rememberPreferenceState<Any?>(UiPrefs.KEY_USE_WALLPAPER_COLOURS, false)
    val densityLabels = mapOf(
        UiDensity.STANDARD.key to stringResource(R.string.fork_ui_density_standard),
        UiDensity.COMPACT.key to stringResource(R.string.fork_ui_density_compact),
    )

    SettingsScaffold(
        title = stringResource(R.string.category_user_interface),
    ) {
        item {
            ListPreference(
                title = { Text(stringResource(R.string.preference_app_theme_title)) },
                summary = { Text(themeNames[ListValues.indexOrFirst(themeValues, theme)]) },
                value = theme,
                onValueChange = { newTheme ->
                    val newThemeInt = newTheme.toIntOrNull()
                    if (newTheme != theme && newThemeInt != null) {
                        storedTheme = newTheme
                        AppCompatDelegate.setDefaultNightMode(newThemeInt)
                        scope.launch(Dispatchers.IO) {
                            withContext(NonCancellable) {
                                try {
                                    val config = ConfigRouter(context)
                                    val restApi = stService?.api
                                    val gui = config.getGui(restApi)
                                    gui.theme = when (newTheme) {
                                        AppCompatDelegate.MODE_NIGHT_YES.toString() -> "dark"
                                        AppCompatDelegate.MODE_NIGHT_NO.toString() -> "light"
                                        else -> "default"
                                    }
                                    config.updateGui(restApi, gui)
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error updating theme with config router", e)
                                }
                            }
                        }
                    }
                },
                values = themeValues.toList(),
                valueToText = { value -> AnnotatedString(themeNames[themeValues.indexOf(value)]) }
            )
        }
        item {
            ListPreference(
                title = { Text(stringResource(R.string.fork_ui_density_title)) },
                summary = { Text(densityLabels[density] ?: densityLabels.getValue(UiDensity.STANDARD.key)) },
                value = density,
                onValueChange = { storedDensity = it },
                values = densityLabels.keys.toList(),
                valueToText = { value -> AnnotatedString(densityLabels[value] ?: value) }
            )
        }
        if (Build.VERSION.SDK_INT >= 31) {
            item {
                SwitchPreference(
                    title = { Text(stringResource(R.string.fork_ui_wallpaper_colours_title)) },
                    summary = { Text(stringResource(R.string.fork_ui_wallpaper_colours_summary)) },
                    value = UiPrefs.wallpaperOf(storedWallpaperColours),
                    onValueChange = { storedWallpaperColours = it },
                )
            }
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.expert_mode_title)) },
                summary = { Text(stringResource(R.string.expert_mode_summary)) },
                state = expertMode,
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.start_into_web_gui_title)) },
                summary = { Text(stringResource(R.string.start_into_web_gui_summary)) },
                state = startInWebGui,
            )
        }
        item {
            SwitchPreference(
                title = { Text(stringResource(R.string.hide_from_recents_title)) },
                summary = { Text(stringResource(R.string.hide_from_recents_summary)) },
                state = hideFromRecents,
            )
        }
    }
}
