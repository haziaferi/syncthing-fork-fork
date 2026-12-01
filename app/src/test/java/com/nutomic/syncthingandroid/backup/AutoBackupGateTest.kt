package com.nutomic.syncthingandroid.backup

import com.google.common.truth.Truth.assertThat
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class AutoBackupGateTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun secondManualOperationWhileOneRuns_changesNothing() {
        val file = tmp.newFile("config.zip")
        var secondRan = false

        val outer = AutoBackupGate.runManualOperation({
            file.writeText("first")
            val inner = AutoBackupGate.runManualOperation({
                secondRan = true
                file.writeText("second")
                "second"
            }, "busy")
            assertThat(inner).isEqualTo("busy")
            "first"
        }, "busy")

        assertThat(outer).isEqualTo("first")
        assertThat(secondRan).isFalse()
        assertThat(file.readText()).isEqualTo("first")
        assertThat(AutoBackupGate.isBlocked(tmp.root)).isFalse()
    }

    @Test
    fun operationAfterTheFirstEnds_runs() {
        AutoBackupGate.runManualOperation({ "first" }, "busy")
        assertThat(AutoBackupGate.runManualOperation({ "second" }, "busy")).isEqualTo("second")
    }
}
