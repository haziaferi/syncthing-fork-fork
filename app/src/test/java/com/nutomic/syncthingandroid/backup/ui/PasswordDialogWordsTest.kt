package com.nutomic.syncthingandroid.backup.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** R33's words behind the ids the dialog uses; [PasswordDialogModelTest] compares only the ids. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37], qualifiers = "en")
class PasswordDialogWordsTest {

    // SPEC:ui-design:R33
    @Test
    fun strings_areR33sWords() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val words = mapOf(
            PasswordDialogModel.of(passwordSet = true, from = OpenedFrom.PASSWORD_ROW).title to "Backup password",
            PasswordDialogModel.of(passwordSet = false, from = OpenedFrom.SWITCH).title to "Set a backup password",
            R.string.fork_backup_password_needed to "Automatic backup needs a password.",
            R.string.fork_backup_password_explanation to
                "Encrypts the device key in every export and backup. You need it to restore. " +
                "Older backups keep the password they were made with.",
            R.string.fork_backup_password_field to "Password",
            R.string.fork_backup_password_too_short to "At least 4 characters.",
            R.string.fork_backup_password_confirm_field to "Confirm password",
            R.string.fork_backup_password_mismatch to "The passwords don't match.",
            R.string.fork_backup_password_remove_warning to "Automatic backup turns off without a password.",
            R.string.fork_backup_password_remove to "Remove password",
            R.string.fork_action_cancel to "Cancel",
            R.string.fork_action_save to "Save",
        )
        for ((id, text) in words) {
            assertWithMessage(context.resources.getResourceEntryName(id))
                .that(context.getString(id)).isEqualTo(text)
        }
    }
}
