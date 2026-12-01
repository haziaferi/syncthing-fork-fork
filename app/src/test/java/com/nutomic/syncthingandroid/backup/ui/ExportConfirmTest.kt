package com.nutomic.syncthingandroid.backup.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.R
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class ExportConfirmTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val utc = TimeZone.getTimeZone("UTC")
    private val context: Context = ApplicationProvider.getApplicationContext()

    // SPEC:ui-design:R32
    @Test
    fun needed_whenTheExportFileExists() {
        val zip = tmp.newFile("config.zip")
        assertThat(ExportConfirm.needed(zip)).isTrue()
    }

    // SPEC:ui-design:R32
    @Test
    fun notNeeded_whenThereIsNoExportFile() {
        assertThat(ExportConfirm.needed(File(tmp.root, "backups/syncthing/config.zip"))).isFalse()
    }

    // SPEC:ui-design:R32
    @Test
    fun words_areTheR32Texts() {
        val time = Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.NOVEMBER, 18, 20, 31)
        }.timeInMillis
        assertThat(ExportConfirm.body(context.resources, time, Locale.UK, utc)).isEqualTo(
            "The export from 18 Nov 2026, 20:31 is overwritten. To keep it, copy it somewhere else first."
        )
        assertThat(context.getString(R.string.fork_backup_export_confirm_title))
            .isEqualTo("Replace the export file?")
        assertThat(context.getString(R.string.fork_backup_export_confirm_action)).isEqualTo("Replace")
        assertThat(context.getString(R.string.fork_action_cancel)).isEqualTo("Cancel")
    }
}
