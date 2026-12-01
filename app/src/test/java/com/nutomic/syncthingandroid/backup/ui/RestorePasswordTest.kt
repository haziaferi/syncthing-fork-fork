package com.nutomic.syncthingandroid.backup.ui

import android.content.Context
import android.content.SharedPreferences
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.service.Constants
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class RestorePasswordTest {

    private lateinit var prefs: SharedPreferences

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear().commit()
    }

    private fun stored() = prefs.getString(Constants.PREF_BACKUP_PASSWORD, "")

    // SPEC:auto-config-backup:R17
    @Test
    fun adopt_setsEnteredPasswordWhenNoneSet() {
        RestorePassword.adopt(prefs, "secret", "")
        assertThat(stored()).isEqualTo("secret")
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun adopt_keepsExistingPassword() {
        prefs.edit().putString(Constants.PREF_BACKUP_PASSWORD, "old").commit()
        RestorePassword.adopt(prefs, "secret", "old")
        assertThat(stored()).isEqualTo("old")
    }

    // SPEC:auto-config-backup:R17
    @Test
    fun adopt_ignoresEmptyEntry() {
        RestorePassword.adopt(prefs, "", "")
        RestorePassword.adopt(prefs, null, "")
        assertThat(prefs.contains(Constants.PREF_BACKUP_PASSWORD)).isFalse()
    }
}
