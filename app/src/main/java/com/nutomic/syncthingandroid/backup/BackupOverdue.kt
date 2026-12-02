package com.nutomic.syncthingandroid.backup

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.preference.PreferenceManager
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.activities.LogActivity
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.Failure
import com.nutomic.syncthingandroid.backup.ui.AutoBackupStatus
import com.nutomic.syncthingandroid.backup.ui.FixAction
import com.nutomic.syncthingandroid.settings.SettingsActivity
import com.nutomic.syncthingandroid.status.BackupFault

/** The 7-day backup notification (spec auto-config-backup R17, ui-design R34). */
object BackupOverdue {

    const val NOTIFICATION_ID = 20
    const val OVERDUE_MS = 7 * 24 * 60 * 60 * 1000L

    /** NotificationHandler's "Other notifications" channel, which is private there. */
    private const val CHANNEL_INFO = "02_syncthing_notifications"
    private const val REQUEST_OPEN = NOTIFICATION_ID
    private const val REQUEST_FIX = NOTIFICATION_ID + 1

    /**
     * The feature is on, a change is waiting, and the last good backup (or, with none, the
     * first waiting change) is 7 days old or more. The change must also have waited longer than
     * the job's longest wait ([AutoBackupScheduler.MAX_WAIT_MS]), so a fresh change after a quiet
     * week, which the job still covers, raises nothing.
     */
    fun due(enabled: Boolean, lastSuccess: Long, pendingChangeAt: Long, now: Long): Boolean =
        enabled && pendingChangeAt > 0 &&
            now - pendingChangeAt >= AutoBackupScheduler.MAX_WAIT_MS &&
            now - (if (lastSuccess > 0) lastSuccess else pendingChangeAt) >= OVERDUE_MS

    /** The current failure's reason as a sentence, or that changes are waiting. */
    fun text(res: Resources, lastSuccess: Long, failure: Failure?): String =
        if (failure != null && AutoBackupStatus.isCurrent(lastSuccess, failure)) {
            BackupFault.reasonSentence(res, failure.reason)
        } else {
            res.getString(R.string.fork_backup_overdue_waiting)
        }

    /** Posts the notification when [due], and cancels it otherwise. */
    @JvmStatic
    @Synchronized
    fun check(context: Context, clock: Clock) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        // A value of another type counts as no good backup: noting a change must not crash.
        val lastSuccess = try {
            prefs.getLong(AutoBackupPrefs.KEY_LAST_SUCCESS, 0L)
        } catch (e: ClassCastException) {
            0L
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!due(
                AutoBackupPrefs.isEnabled(prefs),
                lastSuccess,
                AutoBackupScheduler.pendingChangeAt(context),
                clock.nowMillis(),
            )
        ) {
            manager.cancel(NOTIFICATION_ID)
            return
        }
        val failure = AutoBackupPrefs.lastFailure(prefs)
        val builder = NotificationCompat.Builder(context, CHANNEL_INFO)
            .setSmallIcon(R.drawable.ic_stat_notify)
            .setContentTitle(context.getString(R.string.fork_backup_overdue_title))
            .setContentText(text(context.resources, lastSuccess, failure))
            .setContentIntent(PendingIntent.getActivity(context, REQUEST_OPEN, backupScreen(context), FLAGS))
            .setOnlyAlertOnce(true)
        if (failure != null && AutoBackupStatus.isCurrent(lastSuccess, failure)) {
            val fix = AutoBackupStatus.fixFor(failure.reason)
            builder.addAction(
                R.drawable.ic_stat_notify,
                context.getString(fix.label),
                PendingIntent.getActivity(context, REQUEST_FIX, fixScreen(context, fix), FLAGS),
            )
        }
        manager.notify(NOTIFICATION_ID, builder.build())
    }

    private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    private fun backupScreen(context: Context): Intent =
        Intent(context, SettingsActivity::class.java)
            .putExtra(SettingsActivity.EXTRA_START_DESTINATION, "ImportExport")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * ALLOW_STORAGE, OPEN_STORAGE_SETTINGS and OPEN_LOG open their screen; the others, and a
     * screen this phone lacks, open the backup screen. Below Android 11 storage access is a
     * runtime permission only an activity can ask for, so the backup screen asks.
     */
    private fun fixScreen(context: Context, fix: FixAction): Intent {
        val direct = when (fix) {
            FixAction.ALLOW_STORAGE -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                    .setData(Uri.parse("package:" + context.packageName))
            } else {
                null
            }
            FixAction.OPEN_STORAGE_SETTINGS -> Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
            FixAction.OPEN_LOG -> Intent(context, LogActivity::class.java)
            FixAction.CHANGE_FOLDER, FixAction.SET_PASSWORD -> null
        }
        if (direct == null || direct.resolveActivity(context.packageManager) == null) {
            return backupScreen(context)
        }
        return direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
