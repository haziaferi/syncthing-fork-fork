package com.nutomic.syncthingandroid.settings

import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.navigation3.runtime.EntryProviderScope
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.service.SyncthingService
import me.zhanghai.compose.preference.Preference

fun EntryProviderScope<SettingsRoute>.settingsRootEntry() {
    entry<SettingsRoute.Root> {
        SettingsRootScreen()
    }
}

@Composable
fun SettingsRootScreen() {
    val navigator = LocalSettingsNavigator.current
    val stService = LocalSyncthingService.current
    val stServiceTick = LocalServiceUpdateTick.current

    val isSyncthingOptionsEnabled by remember(stService, stServiceTick) {
        derivedStateOf { stService != null && stService.currentState == SyncthingService.State.ACTIVE }
    }


    SettingsScaffold(
        title = stringResource(R.string.settings_title),
    ) {
        items(RootEntry.entries) { entry ->
            Preference(
                title = { Text(stringResource(entry.title)) },
                summary = { Text(stringResource(entry.summary(isSyncthingOptionsEnabled))) },
                onClick = { navigator.navigateTo(entry.route()) },
                enabled = entry != RootEntry.SYNCTHING_OPTIONS || isSyncthingOptionsEnabled,
            )
        }
    }
}

private fun RootEntry.route(): SettingsRoute = when (this) {
    RootEntry.RUN_CONDITIONS -> SettingsRoute.RunConditions
    RootEntry.BACKUP -> SettingsRoute.ImportExport
    RootEntry.USER_INTERFACE -> SettingsRoute.UserInterface
    RootEntry.BEHAVIOUR -> SettingsRoute.Behavior
    RootEntry.SYNCTHING_OPTIONS -> SettingsRoute.SyncthingOptions
    RootEntry.TROUBLESHOOTING -> SettingsRoute.Troubleshooting
    RootEntry.EXPERIMENTAL -> SettingsRoute.Experimental
    RootEntry.ABOUT -> SettingsRoute.About
}
