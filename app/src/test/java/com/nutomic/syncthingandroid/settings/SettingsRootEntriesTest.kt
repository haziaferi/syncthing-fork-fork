package com.nutomic.syncthingandroid.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class SettingsRootEntriesTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    // SPEC:ui-design:R15
    @Test
    fun entries_inR15Order() {
        assertThat(RootEntry.entries.map { it.name }).containsExactly(
            "RUN_CONDITIONS", "BACKUP", "USER_INTERFACE", "BEHAVIOUR",
            "SYNCTHING_OPTIONS", "TROUBLESHOOTING", "EXPERIMENTAL", "ABOUT",
        ).inOrder()
        assertThat(RootEntry.BACKUP.title).isEqualTo(R.string.fork_settings_backup_title)
    }

    // SPEC:ui-design:R15
    @Test
    fun entries_haveTheR15TitlesAndSummaries() {
        assertThat(RootEntry.entries.map { it.title }).containsExactly(
            R.string.run_conditions_title,
            R.string.fork_settings_backup_title,
            R.string.category_user_interface,
            R.string.category_behaviour,
            R.string.category_syncthing_options,
            R.string.category_debug,
            R.string.category_experimental,
            R.string.category_about,
        ).inOrder()
        assertThat(RootEntry.entries.map { it.summary }).containsExactly(
            R.string.fork_settings_run_conditions_summary,
            R.string.fork_settings_backup_summary,
            R.string.fork_settings_ui_summary,
            R.string.fork_settings_behaviour_summary,
            R.string.fork_settings_syncthing_options_summary,
            R.string.fork_settings_troubleshooting_summary,
            R.string.fork_settings_experimental_summary,
            R.string.fork_settings_about_summary,
        ).inOrder()
    }

    // SPEC:ui-design:R15
    @Test
    fun everyEntry_hasASummary() {
        for (entry in RootEntry.entries) {
            for (running in listOf(true, false)) {
                val text = context.getString(entry.summary(running))
                assertWithMessage("summary of $entry (running=$running)").that(text).isNotEmpty()
            }
            assertThat(context.getString(entry.title)).isNotEmpty()
        }
    }

    // SPEC:ui-design:R15
    @Test
    fun syncthingOptions_summaryWhileStopped() {
        assertThat(RootEntry.SYNCTHING_OPTIONS.summary(false))
            .isEqualTo(R.string.fork_settings_needs_syncthing)
        assertThat(RootEntry.SYNCTHING_OPTIONS.summary(true))
            .isEqualTo(R.string.fork_settings_syncthing_options_summary)
        assertThat(RootEntry.ABOUT.summary(false)).isEqualTo(R.string.fork_settings_about_summary)
    }

    // SPEC:ui-design:R15, SPEC:ui-design:R17
    @Test
    @Config(qualifiers = "en")
    fun titles_areR15sWords_inSentenceCase() {
        assertThat(RootEntry.entries.map { context.getString(it.title) }).containsExactly(
            "Run conditions", "Backup and restore", "User interface", "Behaviour",
            "Syncthing options", "Troubleshooting", "Experimental", "About",
        ).inOrder()
    }

    // SPEC:ui-design:R15, SPEC:ui-design:R41
    @Test
    @Config(qualifiers = "it")
    fun titles_italian() {
        assertThat(RootEntry.entries.map { context.getString(it.title) }).containsExactly(
            "Condizioni di funzionamento", "Backup e ripristino", "Interfaccia utente", "Comportamento",
            "Opzioni di Syncthing", "Risoluzione problemi", "Sperimentale", "Info",
        ).inOrder()
    }

    /** The screen a row opens and the text that names its path use upstream's name for it. */
    private fun checkRowsMatchTheirScreens() {
        val screens = mapOf(
            RootEntry.RUN_CONDITIONS to R.string.run_conditions_title,
            RootEntry.USER_INTERFACE to R.string.category_user_interface,
            RootEntry.SYNCTHING_OPTIONS to R.string.category_syncthing_options,
        )
        for ((entry, screen) in screens) {
            assertWithMessage("$entry").that(context.getString(entry.title)).isEqualTo(context.getString(screen))
        }
    }

    // SPEC:ui-design:R15
    @Test
    @Config(qualifiers = "en")
    fun rows_matchTheirScreens() = checkRowsMatchTheirScreens()

    // SPEC:ui-design:R15
    @Test
    @Config(qualifiers = "de")
    fun rows_matchTheirScreens_andKeepUpstreamsTranslation() {
        checkRowsMatchTheirScreens()
        assertThat(context.getString(RootEntry.RUN_CONDITIONS.title)).isEqualTo("Ausf\u00fchrungsbedingungen")
        assertWithMessage("the hint about local discovery names the row")
            .that(context.getString(R.string.local_discovery_disabled))
            .contains(context.getString(RootEntry.SYNCTHING_OPTIONS.title))
    }
}
