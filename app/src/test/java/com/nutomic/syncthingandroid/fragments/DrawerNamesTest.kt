package com.nutomic.syncthingandroid.fragments

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.ComposeTree
import com.nutomic.syncthingandroid.activities.MainActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The drawer calls each screen by the name the screen itself has. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [37], qualifiers = "en-w411dp-h891dp-xhdpi")
class DrawerNamesTest {

    // SPEC:ui-design:R28
    @Test
    fun backupEntry_saysBackupAndRestore() {
        val main = Robolectric.buildActivity(MainActivity::class.java).get()
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val focusRequested = mutableStateOf(false)
        activity.setContent {
            CompositionLocalProvider(LocalActivity provides main) {
                DrawerContent(stServiceRunning = true, focusRequested = focusRequested)
            }
        }
        ComposeTree.settle()
        val words = ComposeTree.words(activity.window)
        assertThat(words).contains("Backup and restore")
        assertThat(words).doesNotContain("Import and Export")
    }
}
