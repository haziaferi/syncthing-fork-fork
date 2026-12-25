package com.nutomic.syncthingandroid.backup;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.util.Log;

import com.nutomic.syncthingandroid.util.ConfigArchive;

/**
 * Runs {@link AutoBackupJob} on a background thread when the scheduler fires, or only the
 * 7-day check when {@link BackupOverdue} scheduled it for the day a backup becomes overdue.
 */
public class AutoBackupJobService extends JobService {

    private static final String TAG = "AutoBackupJobService";

    @Override
    public boolean onStartJob(final JobParameters params) {
        if (params.getExtras().getBoolean(BackupOverdue.EXTRA_OVERDUE_CHECK, false)) {
            BackupOverdue.check(getApplicationContext(), Clock.SYSTEM);
            return false;
        }
        new Thread(() -> {
            try {
                AutoBackupJob.Result result =
                        AutoBackupJob.execute(getApplicationContext(), Clock.SYSTEM, ConfigArchive::writeZipDirect);
                Log.i(TAG, "Automatic backup: " + result);
            } catch (RuntimeException e) {
                Log.e(TAG, "Automatic backup crashed", e);
            } finally {
                jobFinished(params, false);
            }
        }, TAG).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }
}
