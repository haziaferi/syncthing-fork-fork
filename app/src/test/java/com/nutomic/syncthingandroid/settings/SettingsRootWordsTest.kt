package com.nutomic.syncthingandroid.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** R15's words as the screen shows them; [SettingsRootEntriesTest] compares only resource ids. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37], qualifiers = "en")
class SettingsRootWordsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun summaries(running: Boolean) =
        RootEntry.entries.associate { it.name to context.getString(it.summary(running)) }

    // SPEC:ui-design:R15
    @Test
    fun summaries_areR15sWords() {
        assertThat(summaries(running = true)).containsExactly(
            "RUN_CONDITIONS", "When Syncthing runs: networks, power and schedule",
            "BACKUP", "Automatic backup, password and restore",
            "USER_INTERFACE", "Theme, density and colours",
            "BEHAVIOUR", "Start at boot, control by other apps, overwriting files",
            "SYNCTHING_OPTIONS", "Device name, connections and Web GUI",
            "TROUBLESHOOTING", "Log, issue report and database reset",
            "EXPERIMENTAL", "Tor and proxies",
            "ABOUT", "Versions, licences and privacy policy",
        )
    }

    // SPEC:ui-design:R15
    @Test
    fun syncthingStopped_onlySyncthingOptionsSaysWhenItIsAvailable() {
        assertThat(summaries(running = false))
            .isEqualTo(summaries(running = true) + ("SYNCTHING_OPTIONS" to "Available while Syncthing runs"))
    }
}
