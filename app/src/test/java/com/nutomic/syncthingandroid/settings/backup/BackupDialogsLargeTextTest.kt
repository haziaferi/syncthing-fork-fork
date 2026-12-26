package com.nutomic.syncthingandroid.settings.backup

import android.app.Application
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import com.nutomic.syncthingandroid.ComposeTree
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.backup.ui.OpenedFrom
import com.nutomic.syncthingandroid.backup.ui.PasswordDialogModel
import com.nutomic.syncthingandroid.backup.ui.RestoreConfirmModel
import java.util.Locale
import java.util.TimeZone
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/**
 * The two backup dialogs at 320 dp and 200% text, and in landscape: every field and button is on
 * screen or can be scrolled to (SPEC:ui-design:R36). Native graphics, so text has its real width.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37], qualifiers = "en-w320dp-h568dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackupDialogsLargeTextTest {

    private val res get() = RuntimeEnvironment.getApplication().resources

    private fun dialogWindow(content: @Composable () -> Unit): Window {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        activity.setContent { content() }
        ComposeTree.settle()
        return ShadowDialog.getLatestDialog().window!!
    }

    private fun checkPasswordDialog(model: PasswordDialogModel) {
        val window = dialogWindow { BackupPasswordDialog(model, onSave = {}, onRemove = {}, onDismiss = {}) }
        val controls = listOfNotNull(
            R.string.fork_backup_password_field,
            R.string.fork_backup_password_confirm_field,
            R.string.fork_backup_password_remove.takeIf { model.showRemove },
            R.string.fork_action_save,
            R.string.fork_action_cancel,
        )
        for (control in controls) ComposeTree.assertReachable(window, res.getString(control))
    }

    private fun checkRestoreDialog() {
        val model = RestoreConfirmModel.of(
            res, entryTime = 1_700_000_000_000, needsPassword = true, passwordSet = false,
            Locale.UK, TimeZone.getTimeZone("UTC"),
        )
        val window = dialogWindow {
            RestoreConfirmDialog(model, wrongPassword = true, busy = false, onRestore = {}, onDismiss = {})
        }
        val controls = listOf(
            R.string.fork_backup_restore_password_label,
            R.string.fork_action_restore,
            R.string.fork_action_cancel,
        )
        for (control in controls) ComposeTree.assertReachable(window, res.getString(control))
    }

    // SPEC:ui-design:R36, SPEC:ui-design:R33
    @Test
    fun setPassword_largeText_everyControlReachable() {
        RuntimeEnvironment.setFontScale(2f)
        checkPasswordDialog(PasswordDialogModel.of(passwordSet = false, from = OpenedFrom.SWITCH))
    }

    // SPEC:ui-design:R36, SPEC:ui-design:R33
    @Test
    fun changePassword_largeText_everyControlReachable() {
        RuntimeEnvironment.setFontScale(2f)
        checkPasswordDialog(PasswordDialogModel.of(passwordSet = true, from = OpenedFrom.PASSWORD_ROW))
    }

    // SPEC:ui-design:R36, SPEC:ui-design:R33
    @Test
    @Config(qualifiers = "en-w568dp-h320dp-land-xhdpi")
    fun changePassword_landscape_everyControlReachable() =
        checkPasswordDialog(PasswordDialogModel.of(passwordSet = true, from = OpenedFrom.PASSWORD_ROW))

    // SPEC:ui-design:R36, SPEC:ui-design:R31
    @Test
    fun restore_largeText_everyControlReachable() {
        RuntimeEnvironment.setFontScale(2f)
        checkRestoreDialog()
    }

    // SPEC:ui-design:R36, SPEC:ui-design:R31
    @Test
    @Config(qualifiers = "it-w320dp-h568dp-xhdpi")
    fun restore_largeText_italian_everyControlReachable() {
        RuntimeEnvironment.setFontScale(2f)
        checkRestoreDialog()
    }
}
