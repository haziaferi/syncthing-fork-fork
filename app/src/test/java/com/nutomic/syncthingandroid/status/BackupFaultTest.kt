package com.nutomic.syncthingandroid.status

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Resources
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.FailureReason
import com.nutomic.syncthingandroid.backup.ui.FixAction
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
class BackupFaultTest {

    private val uk = Locale.UK
    private val utc = TimeZone.getTimeZone("UTC")
    private lateinit var res: Resources
    private lateinit var prefs: SharedPreferences

    @Before
    fun setUp() {
        val context: Context = ApplicationProvider.getApplicationContext()
        res = context.resources
        prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().clear().commit()
    }

    private fun at(day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance(utc).apply {
            clear()
            set(2026, Calendar.NOVEMBER, day, hour, minute, 0)
        }.timeInMillis

    private fun failure(millis: Long, reason: FailureReason): AutoBackupPrefs.Failure {
        AutoBackupPrefs.recordFailure(prefs, millis, reason)
        return AutoBackupPrefs.lastFailure(prefs)!!
    }

    private fun card(lastSuccess: Long, failure: AutoBackupPrefs.Failure?): FaultCard? =
        BackupFault.card(res, lastSuccess, failure, uk, utc)

    // SPEC:ui-design:R34
    @Test
    fun noStorage_matchesR34() {
        val card = card(at(20, 9, 14), failure(at(21, 10, 2), FailureReason.NO_STORAGE_ACCESS))!!
        assertThat(card.title).isEqualTo("Backup failed")
        assertThat(card.text).isEqualTo("No storage access. Last good backup 20 Nov 2026, 09:14.")
        assertThat(card.actionLabel).isEqualTo("Allow storage access")
        assertThat(card.action).isEqualTo(FaultAction.BackupFix(FixAction.ALLOW_STORAGE))
    }

    // SPEC:ui-design:R34
    @Test
    fun failureOlderThanSuccess_noCard() {
        val f = failure(at(21, 10, 2), FailureReason.OUT_OF_SPACE)
        assertThat(card(at(22, 8, 0), f)).isNull()
    }

    // SPEC:ui-design:R34
    @Test
    fun noFailure_noCard() {
        assertThat(card(at(20, 9, 14), null)).isNull()
        assertThat(card(0, null)).isNull()
    }

    // SPEC:ui-design:R34
    @Test
    fun passwordRemoved_automaticBackupIsOff() {
        val card = card(at(20, 9, 14), failure(at(21, 10, 2), FailureReason.PASSWORD_REMOVED))!!
        assertThat(card.title).isEqualTo("Automatic backup is off")
        assertThat(card.text).startsWith("No password is set. ")
        assertThat(card.text).endsWith("Last good backup 20 Nov 2026, 09:14.")
        assertThat(card.actionLabel).isEqualTo("Set password")
        assertThat(card.action).isEqualTo(FaultAction.BackupFix(FixAction.SET_PASSWORD))
    }

    // SPEC:ui-design:R34
    @Test
    fun neverSucceeded_noGoodBackupYet() {
        val card = card(0, failure(at(21, 10, 2), FailureReason.FOLDER_NOT_WRITABLE))!!
        assertThat(card.title).isEqualTo("Backup failed")
        assertThat(card.text).isEqualTo("Can't write to the backup folder. No good backup yet.")
        assertThat(card.actionLabel).isEqualTo("Change folder")
    }

    // SPEC:ui-design:R34
    @Test
    fun everyReason_hasASentence() {
        val seen = HashSet<String>()
        // Every reason an automatic backup can record; EXPORT_NOT_ENCRYPTED comes from a restore only.
        for (reason in FailureReason.values().filter { it != FailureReason.EXPORT_NOT_ENCRYPTED }) {
            val sentence = BackupFault.reasonSentence(res, reason)
            assertWithMessage(reason.name).that(sentence).isNotEmpty()
            assertWithMessage(reason.name).that(seen.add(sentence)).isTrue()
            // Each on its own: PASSWORD_REMOVED stays while no password is set.
            prefs.edit().clear().commit()
            val card = card(0, failure(at(21, 10, 2), reason))!!
            assertWithMessage(reason.name).that(card.text).startsWith(sentence + " ")
        }
    }
}
