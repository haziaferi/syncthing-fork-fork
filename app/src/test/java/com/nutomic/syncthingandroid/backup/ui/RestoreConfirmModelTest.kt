package com.nutomic.syncthingandroid.backup.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class RestoreConfirmModelTest {

    private val utc = TimeZone.getTimeZone("UTC")
    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    private val backupTime: Long = Calendar.getInstance(utc).apply {
        clear()
        set(2026, Calendar.NOVEMBER, 24, 21, 40)
    }.timeInMillis

    private fun model(needsPassword: Boolean, passwordSet: Boolean) =
        RestoreConfirmModel.of(context.resources, backupTime, needsPassword, passwordSet, Locale.UK, utc)

    // SPEC:ui-design:R31
    @Test
    fun of_bodyNamesTheBackupTime() {
        assertThat(model(needsPassword = false, passwordSet = true).body).isEqualTo(
            "Your setup is replaced with the one from 24 Nov 2026, 21:40, and this phone takes over " +
                "that setup's device ID. Turn Syncthing off on the old phone first. " +
                "If the restore fails, nothing changes."
        )
    }

    // SPEC:ui-design:R31
    @Test
    fun of_passwordFieldOnlyWhenNeeded() {
        assertThat(model(needsPassword = true, passwordSet = false).showPassword).isTrue()
        assertThat(model(needsPassword = true, passwordSet = true).showPassword).isTrue()
        assertThat(model(needsPassword = false, passwordSet = true).showPassword).isFalse()
        assertThat(model(needsPassword = false, passwordSet = false).showPassword).isFalse()
    }

    // SPEC:ui-design:R31
    @Test
    fun of_helperOnlyWhenNoPasswordSet() {
        assertThat(model(needsPassword = true, passwordSet = false).showHelper).isTrue()
        assertThat(model(needsPassword = true, passwordSet = true).showHelper).isFalse()
        assertThat(model(needsPassword = false, passwordSet = false).showHelper).isFalse()
    }

    // SPEC:ui-design:R31
    @Test
    fun resultText_listRestoreSaysBackupRestored() {
        assertThat(RestoreOutcome.resultText(context.resources, ConfigResult.Done, false))
            .isEqualTo("Backup restored")
    }

    // SPEC:ui-design:R32
    @Test
    fun resultText_exportFileRestoreSaysConfigurationRestored() {
        assertThat(RestoreOutcome.resultText(context.resources, ConfigResult.Done, true))
            .isEqualTo("Configuration restored")
    }

    // SPEC:ui-design:R31
    @Test
    fun resultText_failureIsTheSameForBoth() {
        assertThat(RestoreOutcome.resultText(context.resources, ConfigResult.WrongPassword, false))
            .isEqualTo("Restore failed: wrong password")
        assertThat(RestoreOutcome.resultText(context.resources, ConfigResult.Failed(null), true))
            .isEqualTo("Restore failed. Nothing changed.")
    }

    // SPEC:ui-design:R31
    @Test
    fun themeMode_readsTheStoredPreference() {
        val prefs = androidx.preference.PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear().putString(com.nutomic.syncthingandroid.service.Constants.PREF_APP_THEME, "2").commit()
        assertThat(RestoreOutcome.themeMode(prefs)).isEqualTo(2)
        prefs.edit().clear().commit()
        assertThat(RestoreOutcome.themeMode(prefs)).isEqualTo(-1)
    }
}
