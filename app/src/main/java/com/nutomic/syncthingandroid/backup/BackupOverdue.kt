package com.nutomic.syncthingandroid.backup

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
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

    /** The one-off check at [dueAt]; 0 and [AutoBackupScheduler.JOB_ID] are taken. */
    const val CHECK_JOB_ID = 1002
    const val EXTRA_OVERDUE_CHECK = "overdue_check"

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

    /** The first moment [due] holds if nothing else happens, or null when it never will. */
    fun dueAt(enabled: Boolean, lastSuccess: Long, pendingChangeAt: Long): Long? =
        if (!enabled || pendingChangeAt <= 0) {
            null
        } else {
            maxOf(
                pendingChangeAt + AutoBackupScheduler.MAX_WAIT_MS,
                (if (lastSuccess > 0) lastSuccess else pendingChangeAt) + OVERDUE_MS,
            )
        }

    /** The current failure's reason as a sentence, or that changes are waiting. */
    fun text(res: Resources, lastSuccess: Long, failure: Failure?): String =
        if (failure != null && AutoBackupStatus.isCurrent(lastSuccess, failure)) {
            BackupFault.reasonSentence(res, failure.reason)
        } else {
            res.getString(R.string.fork_backup_overdue_waiting)
        }

    /**
     * Posts the notification when [due], and cancels it otherwise. When it is not due yet, a
     * one-off job runs this again at [dueAt]: after a lasting failure nothing else may call it
     * when day 7 passes.
     */
    @JvmStatic
    @Synchronized
    fun check(context: Context, clock: Clock) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        val lastSuccess = prefs.getLong(AutoBackupPrefs.KEY_LAST_SUCCESS, 0L)
        val enabled = AutoBackupPrefs.isEnabled(prefs)
        val pendingChangeAt = AutoBackupScheduler.pendingChangeAt(context)
        val now = clock.nowMillis()
        // A success from the future was recorded while the clock was ahead; counting from it
        // would hold the notification back until a week after that date.
        val countFrom = if (lastSuccess > now) 0L else lastSuccess
        val manager = context.getSystemService(NotificationManager::class.java)
        val jobs = context.getSystemService(JobScheduler::class.java)
        if (!due(enabled, countFrom, pendingChangeAt, now)) {
            manager.cancel(NOTIFICATION_ID)
            val at = dueAt(enabled, countFrom, pendingChangeAt)
            if (at == null) jobs.cancel(CHECK_JOB_ID) else scheduleCheck(context, jobs, at, now)
            return
        }
        jobs.cancel(CHECK_JOB_ID)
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

    private const val EXTRA_DUE_AT = "due_at"

    /**
     * Schedules the check for [at], unless it already is: every settings change runs [check],
     * a restore commits many at once, and Android 12+ limits how often an app may call schedule().
     */
    private fun scheduleCheck(context: Context, jobs: JobScheduler, at: Long, now: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
            jobs.getPendingJob(CHECK_JOB_ID)?.extras?.getLong(EXTRA_DUE_AT, -1L) == at
        ) {
            return
        }
        val extras = PersistableBundle().apply {
            putBoolean(EXTRA_OVERDUE_CHECK, true)
            putLong(EXTRA_DUE_AT, at)
        }
        jobs.schedule(
            JobInfo.Builder(CHECK_JOB_ID, ComponentName(context, AutoBackupJobService::class.java))
                .setMinimumLatency(maxOf(0L, at - now))
                .setPersisted(true)
                .setExtras(extras)
                .build(),
        )
    }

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
            FixAction.CHANGE_FOLDER, FixAction.SET_PASSWORD, FixAction.CHANGE_PASSWORD -> null
        }
        if (direct == null || direct.resolveActivity(context.packageManager) == null) {
            return backupScreen(context)
        }
        return direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
