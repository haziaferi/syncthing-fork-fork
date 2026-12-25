package com.nutomic.syncthingandroid

import android.os.StrictMode
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.nutomic.syncthingandroid.service.Constants
import com.nutomic.syncthingandroid.status.GlanceSurfaces
import com.nutomic.syncthingandroid.util.ConfigImporter
import java.io.File
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the app does when its process starts. Most tests replace the Application class, so they skip it. */
@RunWith(RobolectricTestRunner::class)
@Config(application = SyncthingApp::class, sdk = [37])
class SyncthingAppTest {

    private val app: SyncthingApp = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        // SyncthingApp sets these for the whole process, which other tests share.
        GlanceSurfaces.resetForTest()
        StrictMode.setVmPolicy(StrictMode.VmPolicy.LAX)
    }

    // SPEC:auto-config-backup:R17: a restore is all or nothing, also when the app dies in it.
    @Test
    fun start_undoesAnInterruptedImport() {
        val rollback = File(app.filesDir, ConfigImporter.ROLLBACK_DIR)
        assertThat(rollback.mkdirs()).isTrue()
        File(rollback, Constants.CONFIG_FILE).writeText("before the import")
        File(rollback, ConfigImporter.COMMIT_MARKER).writeText("")
        val live = File(app.filesDir, Constants.CONFIG_FILE)
        live.writeText("from the archive")

        app.onCreate()

        assertThat(live.readText()).isEqualTo("before the import")
        assertThat(ConfigImporter.isRollbackPending(app.filesDir)).isFalse()
    }
}
