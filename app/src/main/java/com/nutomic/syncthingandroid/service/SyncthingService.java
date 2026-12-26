package com.nutomic.syncthingandroid.service;

import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.Nullable;

import com.google.common.io.Files;
import com.nutomic.syncthingandroid.backup.AutoBackupGate;
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs;
import com.nutomic.syncthingandroid.backup.AutoBackupScheduler;
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.FailureReason;
import com.nutomic.syncthingandroid.backup.AutoBackupPrefs.ManualOp;
import com.nutomic.syncthingandroid.backup.BackupOverdue;
import com.nutomic.syncthingandroid.backup.Clock;
import com.nutomic.syncthingandroid.backup.ui.ConfigResult;
import com.nutomic.syncthingandroid.backup.ui.ConfigResults;
import com.nutomic.syncthingandroid.backup.ui.RestorePassword;
import com.nutomic.syncthingandroid.backup.ui.RestoreSources;
import com.nutomic.syncthingandroid.R;
import com.nutomic.syncthingandroid.SyncthingApp;
import com.nutomic.syncthingandroid.http.PollWebGuiAvailableTask;
import com.nutomic.syncthingandroid.model.Device;
import com.nutomic.syncthingandroid.model.Folder;
import com.nutomic.syncthingandroid.runstate.LiveRunState;
import com.nutomic.syncthingandroid.runstate.RunSnapshot;
import com.nutomic.syncthingandroid.util.CertificateValidator;
import com.nutomic.syncthingandroid.util.ConfigArchive;
import com.nutomic.syncthingandroid.util.ConfigImporter;
import com.nutomic.syncthingandroid.util.ConfigRouter;
import com.nutomic.syncthingandroid.util.ConfigXml;
import com.nutomic.syncthingandroid.util.FileUtils;
import com.nutomic.syncthingandroid.util.PermissionUtil;
import com.nutomic.syncthingandroid.util.Util;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.inject.Inject;

import kotlin.Unit;
import kotlin.jvm.functions.Function1;

/**
 * Holds the native syncthing instance and provides an API to access it.
 */
public class SyncthingService extends Service {

    private static final String TAG = "SyncthingService";

    /** Folder in the app's cache for the private copy a restore reads. */
    private static final String RESTORE_COPY_DIR = "restore-copy";

    private Boolean ENABLE_VERBOSE_LOG = false;

    /**
     * Intent action to perform a Syncthing restart.
     */
    public static final String ACTION_RESTART =
            ".SyncthingService.RESTART";

    /**
     * Intent action from the "Run anyway" and "Follow rules" shortcuts and buttons, and from the
     * START and FOLLOW broadcasts: start Syncthing if the rules now allow it, also after a fault.
     */
    public static final String ACTION_START_IF_ALLOWED =
            ".SyncthingService.START_IF_ALLOWED";

    /**
     * Intent action to perform a Syncthing stop.
     */
    public static final String ACTION_STOP =
            ".SyncthingService.STOP";

    /**
     * Intent action to reset Syncthing's database.
     */
    public static final String ACTION_RESET_DATABASE =
            ".SyncthingService.RESET_DATABASE";

    /**
     * Intent action to reset Syncthing's delta indexes.
     */
    public static final String ACTION_RESET_DELTAS =
            ".SyncthingService.RESET_DELTAS";

    public static final String ACTION_REFRESH_NETWORK_INFO =
            ".SyncthingService.REFRESH_NETWORK_INFO";

    /**
     * Intent action to permanently ignore a device connection request.
     */
    public static final String ACTION_IGNORE_DEVICE =
            ".SyncthingService.IGNORE_DEVICE";

    /**
     * Intent action to permanently ignore a folder share request.
     */
    public static final String ACTION_IGNORE_FOLDER =
            ".SyncthingService.IGNORE_FOLDER";

    /**
     * Intent action to override folder changes.
     */
    public static final String ACTION_OVERRIDE_CHANGES =
            ".SyncthingService.OVERRIDE_CHANGES";

    /**
     * Intent action to revert local folder changes.
     */
    public static final String ACTION_REVERT_LOCAL_CHANGES =
            ".SyncthingService.REVERT_LOCAL_CHANGES";


    /**
     * Extra used together with ACTION_IGNORE_DEVICE, ACTION_IGNORE_FOLDER.
     */
    public static final String EXTRA_NOTIFICATION_ID =
            ".SyncthingService.EXTRA_NOTIFICATION_ID";

    /**
     * Extra used together with ACTION_IGNORE_DEVICE
     */
    public static final String EXTRA_DEVICE_ID =
            ".SyncthingService.EXTRA_DEVICE_ID";

    /**
     * Extra used together with ACTION_IGNORE_DEVICE
     */
    public static final String EXTRA_DEVICE_ADDRESS =
            ".SyncthingService.EXTRA_DEVICE_ADDRESS";

    /**
     * Extra used together with ACTION_IGNORE_DEVICE
     */
    public static final String EXTRA_DEVICE_NAME =
            ".SyncthingService.EXTRA_DEVICE_NAME";

    /**
     * Extra used together with ACTION_IGNORE_FOLDER
     */
    public static final String EXTRA_FOLDER_ID =
            ".SyncthingService.EXTRA_FOLDER_ID";

    /**
     * Extra used together with ACTION_IGNORE_FOLDER
     */
    public static final String EXTRA_FOLDER_LABEL =
            ".SyncthingService.EXTRA_FOLDER_LABEL";

    /**
     * Extra used together with ACTION_STOP.
     */
    public static final String EXTRA_STOP_AFTER_CRASHED_NATIVE =
            ".SyncthingService.EXTRA_STOP_AFTER_CRASHED_NATIVE";

    /**
     * Extra used together with ACTION_STOP, ACTION_RESTART when {@link SyncthingRunnable} sends
     * them: the {@link SyncthingRunnable#launchId} of the Syncthing that ended.
     */
    public static final String EXTRA_NATIVE_LAUNCH =
            ".SyncthingService.EXTRA_NATIVE_LAUNCH";

    public interface OnServiceStateChangeListener {
        void onServiceStateChange(State currentState);
    }

    /**
     * Outcome of {@link #replaceHttpsCertificate} / {@link #resetHttpsCertificate}.
     */
    public enum HttpsCertReplaceResult {
        /** The new certificate was applied and Syncthing came back online serving it. */
        SUCCESS,
        /** The files were written but Syncthing is not currently meant to run; applies on next start. */
        SUCCESS_PENDING_START,
        /** Writing the files failed; the previous certificate was restored. Carries a detail message. */
        FAILED,
        /**
         * Syncthing came online but was not serving the new certificate: it could not load the
         * cert/key pair and generated a replacement self-signed certificate instead of failing.
         * The previous certificate has been restored.
         */
        FAILED_CERT_REJECTED,
        /** Syncthing did not come back online at all; the previous certificate was restored. */
        FAILED_NOT_ONLINE
    }

    public interface OnHttpsCertReplaceResultListener {
        void onResult(HttpsCertReplaceResult result, @Nullable String errorDetail);
    }

    /**
     * Indicates the current state of SyncthingService and of Syncthing itself.
     */
    public enum State {
        /**
         * Service is initializing, Syncthing was not started yet.
         */
        INIT,
        /**
         * Syncthing binary is starting.
         */
        STARTING,
        /**
         * Syncthing binary is running,
         * Rest API is available,
         * RestApi class read the config and is fully initialized.
         */
        ACTIVE,
        /**
         * Syncthing binary is shutting down.
         */
        DISABLED,
        /**
         * There is some problem that prevents Syncthing from running.
         */
        ERROR,
    }

    /**
     * Initialize the service with State.DISABLED as {@link RunConditionMonitor} will
     * send an update if we should run the binary after it got instantiated in
     * {@link #onStartCommand}.
     */
    // Volatile: a restore reads it off the main thread (waitUntil).
    private volatile State mCurrentState = State.DISABLED;
    private ConfigRouter mConfigRouter;
    private ConfigXml mConfig;
    private Thread mSyncthingRunnableThread = null;
    private Handler mHandler;

    private final HashSet<OnServiceStateChangeListener> mOnServiceStateChangeListeners = new HashSet<>();
    private final SyncthingServiceBinder mBinder = new SyncthingServiceBinder(this);

    private @Nullable
    PollWebGuiAvailableTask mPollWebGuiAvailableTask = null;

    private @Nullable
    RestApi mRestApi = null;

    private @Nullable
    EventProcessor mEventProcessor = null;

    private @Nullable
    RunConditionMonitor mRunConditionMonitor = null;

    private @Nullable
    SyncthingRunnable mSyncthingRunnable = null;

    @Inject
    NotificationHandler mNotificationHandler;

    @Inject
    SharedPreferences mPreferences;

    /**
     * Object that must be locked upon accessing mCurrentState
     */
    private final Object mStateLock = new Object();

    /**
     * Stores the result of the last should run decision received by OnShouldRunChangedListener.
     */
    private boolean mLastDeterminedShouldRun = false;

    /**
     * True if the user granted the storage permission.
     */
    private boolean mStoragePermissionGranted = false;

    /**
     * True while a restore swaps the configuration in or an export reads it. Decisions are
     * recorded but not acted on, and run conditions leave config.xml alone; {@link #releaseHold}
     * decides once when it ends. One for the process, as that work can outlive its service: after
     * Exit and a new start, the new service waits for it too. {@link AutoBackupGate} lets one
     * export or restore run at a time, so the hold never has two owners.
     */
    private static volatile boolean sImportInProgress = false;

    /** The service created last, which {@link #releaseHold} lets decide unless it is destroyed. */
    private static WeakReference<SyncthingService> sLatest = new WeakReference<>(null);

    /** Set first in {@link #onDestroy}: from then on nothing starts, and a stop does not wait. */
    private volatile boolean mDestroyed = false;

    /** The stop that waits for State.STARTING to end, or null. At most one waits. */
    private @Nullable Runnable mDeferredShutdown = null;

    /**
     * Starts the native binary.
     */
    @Override
    public void onCreate() {
        super.onCreate();
        sLatest = new WeakReference<>(this);
        ((SyncthingApp) getApplication()).component().inject(this);
        ENABLE_VERBOSE_LOG = AppPrefs.getPrefVerboseLog(mPreferences);
        LogV("onCreate");
        mConfigRouter = new ConfigRouter(SyncthingService.this);
        mHandler = new Handler();

        /**
         * If runtime permissions are revoked, android kills and restarts the service.
         * We need to recheck if we still have the storage permission.
         */
        mStoragePermissionGranted = PermissionUtil.haveStoragePermission(this);

        if (mNotificationHandler != null) {
            mNotificationHandler.setAppShutdownInProgress(false);
        }
        LiveRunState.onForceChoice(mPreferences.getInt(Constants.PREF_BTNSTATE_FORCE_START_STOP,
                Constants.BTNSTATE_NO_FORCE_START_STOP));
        LiveRunState.onServiceState(mCurrentState);
        LiveRunState.addListener(mRunStateListener);
        BackupOverdue.check(this, Clock.SYSTEM);
        if (haveStorageAccess() && !AutoBackupGate.isBlocked(getFilesDir())) {
            ConfigArchive.deleteUnfinishedExport(getBackupZipFile());
        }
    }

    /** Redraws the notification when the run state changes; only posts, as mStateLock may be held. */
    private final Function1<RunSnapshot, Unit> mRunStateListener = snapshot -> {
        mHandler.post(() -> mNotificationHandler.updatePersistentNotification(this));
        return Unit.INSTANCE;
    };

    /**
     * Handles intent actions, e.g. {@link #ACTION_RESTART}
     */
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "onStartCommand");
        if (!mStoragePermissionGranted) {
            Log.e(TAG, "User revoked storage permission. Stopping service.");
            if (mNotificationHandler != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && intent != null) {
                    // Android ends the app when a service started with startForegroundService()
                    // stops without having called startForeground(). Its own restart (no intent)
                    // needs no such call and may refuse it, as the app is in the background.
                    mNotificationHandler.updatePersistentNotification(this);
                    stopForeground(true);
                }
                mNotificationHandler.showStoragePermissionRevokedNotification();
            }
            stopSelf();
            return START_NOT_STICKY;
        }

        // Before the run condition monitor: it reads the config and may start Syncthing, which at
        // boot can take longer than Android waits for startForeground().
        mNotificationHandler.updatePersistentNotification(this);

        // Run condition monitor is enabled.
        if (mRunConditionMonitor == null) {
            /**
             * Instantiate the run condition monitor on first onStartCommand and
             * enable callback on run condition change affecting the final decision to
             * run/terminate syncthing. After initial run conditions are collected
             * the first decision is sent to {@link onShouldRunDecisionChanged}.
             */
            mRunConditionMonitor = new RunConditionMonitor(SyncthingService.this,
                this::onShouldRunDecisionChanged,
                this::applyCustomRunConditions
            );
        }

        if (intent == null) {
            return START_STICKY;
        }

        if (intent.hasExtra(EXTRA_NATIVE_LAUNCH) && (mSyncthingRunnable == null
                || mSyncthingRunnable.launchId != intent.getIntExtra(EXTRA_NATIVE_LAUNCH, 0))) {
            Log.i(TAG, "Ignoring " + intent.getAction() + " from a Syncthing that was stopped or replaced since.");
            return START_STICKY;
        }

        if ((ACTION_RESET_DATABASE.equals(intent.getAction()) || ACTION_RESET_DELTAS.equals(intent.getAction()))
                && (mCurrentState == State.STARTING || sImportInProgress)) {
            resetLater(intent, startId, 0);
            return START_STICKY;
        }

        if (ACTION_START_IF_ALLOWED.equals(intent.getAction())) {
            // Decide with the force choice the shortcut just stored, whatever order its broadcast
            // and this start arrive in.
            mRunConditionMonitor.updateShouldRunDecision();
        }

        if (ACTION_RESTART.equals(intent.getAction()) && (mCurrentState == State.ACTIVE
                || (mCurrentState == State.STARTING && intent.hasExtra(EXTRA_NATIVE_LAUNCH)))) {
            if (mCurrentState == State.STARTING) {
                // Syncthing itself ended to be restarted: no start is left that shutdown() could wait for.
                mCurrentState = State.ERROR;
            }
            // shutdown() drops a stop that still waited for the start to end, so honour it here.
            shutdown(mLastDeterminedShouldRun ? State.INIT : State.DISABLED);
            if (mLastDeterminedShouldRun) {
                launchStartupTask(SyncthingRunnable.Command.main);
            }
        } else if (startsOnRequest(intent.getAction(), mCurrentState, mLastDeterminedShouldRun,
                sImportInProgress)) {
            // Fork: "Restart app", or a "Run anyway" or "Follow rules" shortcut, after a fault that left
            // Syncthing stopped though the rules let it run (SPEC:ui-design:R20, R23).
            launchStartupTask(SyncthingRunnable.Command.main);
        } else if (ACTION_STOP.equals(intent.getAction())) {
            if (intent.getBooleanExtra(EXTRA_STOP_AFTER_CRASHED_NATIVE, false)) {
                /**
                 * We were requested to stop the service because the syncthing native binary crashed.
                 * Changing mCurrentState prevents the "defer until syncthing is started" routine we normally
                 * use for clean shutdown to take place. Instead, we will immediately shutdown the crashed
                 * instance forcefully.
                 */
                mCurrentState = State.ERROR;
                LiveRunState.onFault();
                shutdown(State.DISABLED);
            } else {
                // Graceful shutdown.
                if (mCurrentState == State.STARTING ||
                        mCurrentState == State.ACTIVE) {
                    shutdown(State.DISABLED);
                }
            }
        } else if (ACTION_RESET_DATABASE.equals(intent.getAction())) {
            /**
             * 1. Stop syncthing native if it's running.
             * 2. Reset the database, syncthing native will exit after performing the reset.
             * 3. Relaunch syncthing native if it was previously running.
             */
            Log.i(TAG, "Invoking reset of database");
            if (mCurrentState != State.DISABLED) {
                // Shutdown synchronously.
                shutdown(State.DISABLED);
            }
            new SyncthingRunnable(this, SyncthingRunnable.Command.resetdatabase).run();
            if (mLastDeterminedShouldRun) {
                launchStartupTask(SyncthingRunnable.Command.main);
            }
        } else if (ACTION_RESET_DELTAS.equals(intent.getAction())) {
            /**
             * 1. Stop syncthing native if it's running.
             * 2. Reset delta index, syncthing native will NOT exit after performing the reset.
             * 3. If syncthing was previously NOT running:
             * 3.1  Schedule a shutdown of the native binary after it left State.STARTING (to State.ACTIVE).
             *      This is the moment, when the reset delta index work was completed and Web UI came up.
             * 3.2  The shutdown gets deferred until State.ACTIVE was reached and then syncthing native will
             *      be shutdown synchronously.
             */
            Log.i(TAG, "Invoking reset of delta indexes");
            if (mCurrentState != State.DISABLED) {
                // Shutdown synchronously.
                shutdown(State.DISABLED);
            }
            launchStartupTask(SyncthingRunnable.Command.resetdeltas);
            if (!mLastDeterminedShouldRun) {
                // Shutdown if syncthing was not running before the UI action was raised.
                shutdown(State.DISABLED);
            }
        } else if (ACTION_REFRESH_NETWORK_INFO.equals(intent.getAction())) {
            if (mRunConditionMonitor != null) {
                mRunConditionMonitor.updateShouldRunDecision();
            }
        } else if (ACTION_IGNORE_DEVICE.equals(intent.getAction())) {
            mConfigRouter.ignoreDevice(
                    mRestApi,
                    intent.getStringExtra(EXTRA_DEVICE_ID),
                    intent.getStringExtra(EXTRA_DEVICE_NAME),
                    intent.getStringExtra(EXTRA_DEVICE_ADDRESS)
            );
            mNotificationHandler.cancelConsentNotification(intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0));
        } else if (ACTION_IGNORE_FOLDER.equals(intent.getAction())) {
            mConfigRouter.ignoreFolder(
                    mRestApi,
                    intent.getStringExtra(EXTRA_DEVICE_ID),
                    intent.getStringExtra(EXTRA_FOLDER_ID),
                    intent.getStringExtra(EXTRA_FOLDER_LABEL)
            );
            mNotificationHandler.cancelConsentNotification(intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0));
        } else if (ACTION_OVERRIDE_CHANGES.equals(intent.getAction()) && mCurrentState == State.ACTIVE) {
            mRestApi.overrideChanges(intent.getStringExtra(EXTRA_FOLDER_ID));
        } else if (ACTION_REVERT_LOCAL_CHANGES.equals(intent.getAction()) && mCurrentState == State.ACTIVE) {
            mRestApi.revertLocalChanges(intent.getStringExtra(EXTRA_FOLDER_ID));
        } else {
            afterFreshServiceInstanceStart();
        }
        return START_STICKY;
    }

    /**
     * Whether a start request with {@code action} starts Syncthing. "Restart app" and the
     * shortcuts' start request do once Syncthing is stopped and the rules let it run: after a
     * fault the decision stays "run", so no decision change would start it. A plain start, as
     * every app open sends, never does, and nothing starts while an export or a restore runs.
     */
    static boolean startsOnRequest(String action, State state, boolean shouldRun, boolean importing) {
        boolean asks = ACTION_RESTART.equals(action) || ACTION_START_IF_ALLOWED.equals(action);
        return asks && state == State.DISABLED && shouldRun && !importing;
    }

    /**
     * Asks for the reset again until no start, export or restore is under way. A reset stops
     * Syncthing first, but while STARTING shutdown() only schedules itself, so the reset would
     * run beside the starting binary. A start that takes longer than a restore waits for is
     * ended, as a reset may be the user's way out of it.
     */
    private void resetLater(Intent reset, int startId, long waitedMs) {
        mHandler.postDelayed(() -> {
            if (mDestroyed) {
                Log.w(TAG, "The service is gone; dropping " + reset.getAction());
                return;
            }
            if (sImportInProgress || (mCurrentState == State.STARTING && waitedMs < STARTING_WAIT_MS)) {
                resetLater(reset, startId, sImportInProgress ? 0 : waitedMs + 1000);
                return;
            }
            if (mCurrentState == State.STARTING) {
                Log.w(TAG, "Syncthing is still starting; ending it for " + reset.getAction());
                // As after a crash: leaving STARTING makes shutdown() act at once.
                mCurrentState = State.ERROR;
                shutdown(State.DISABLED);
            }
            onStartCommand(reset, 0, startId);
        }, 1000);
    }

    /**
     * Event handler ot catch a fresh service startup right after the run condition evaluation took place
     * and SyncthingNative may be starting in the background meanwhilst or non-present.
     */
    private void afterFreshServiceInstanceStart() {
        LogV("afterFreshServiceInstanceStart: Service started from scratch, SyncthingNative is going to STATE_" + mCurrentState + " meanwhilst ...");
        if (mCurrentState == State.DISABLED && !sImportInProgress) {
            // Read and parse the config from disk.
            ConfigXml configXml = new ConfigXml(this);
            try {
                configXml.loadConfig();
            } catch (ConfigXml.OpenConfigException e) {
                mNotificationHandler.showCrashedNotification(R.string.config_read_failed, "afterFreshServiceInstanceStart:OpenConfigException");
                synchronized (mStateLock) {
                    onServiceStateChange(State.ERROR);
                }
                stopSelf();
                return;
            }
        }
    }

    /**
     * After run conditions monitored by {@link RunConditionMonitor} changed and
     * it had an influence on the decision to run/terminate syncthing, this
     * function is called to notify this class to run/terminate the syncthing binary.
     * {@link #onServiceStateChange} is called while applying the decision change.
     */
    private void onShouldRunDecisionChanged(boolean newShouldRunDecision) {
        if (newShouldRunDecision != mLastDeterminedShouldRun) {
            Log.i(TAG, "shouldRun decision changed to " + newShouldRunDecision + " according to configured run conditions.");
            mLastDeterminedShouldRun = newShouldRunDecision;
            if (newShouldRunDecision) {
                // A stop still waiting for the start to end belongs to the old decision.
                cancelDeferredShutdown();
            }
            if (sImportInProgress) {
                // The export or restore decides once when it ends, with the restored rules.
                Log.i(TAG, "An export or a restore is running; the new decision waits for it.");
                return;
            }

            // React to the shouldRun condition change.
            if (newShouldRunDecision) {
                // Start syncthing.
                switch (mCurrentState) {
                    case DISABLED:
                    case INIT:
                        launchStartupTask(SyncthingRunnable.Command.main);
                        break;
                    case STARTING:
                    case ACTIVE:
                    case ERROR:
                        break;
                    default:
                        break;
                }
            } else {
                // Stop syncthing.
                if (mCurrentState == State.DISABLED) {
                    return;
                }
                shutdown(State.DISABLED);
            }
        }
    }

    /**
     * After sync preconditions changed, we need to inform {@link RestApi} to pause or
     * unpause devices and folders as defined in per-object sync preferences.
     */
    private void applyCustomRunConditions(RunConditionMonitor runConditionMonitor) {
        if (sImportInProgress) {
            // config.xml is being read or replaced; the hold's release re-decides.
            return;
        }
        synchronized (mStateLock) {
            if (mRestApi != null && mCurrentState == State.ACTIVE) {
                // Forward event because syncthing is running.
                mRestApi.applyCustomRunConditions(runConditionMonitor);
                return;
            }
        }

        Boolean configChanged = false;
        ConfigXml configXml;

        // Read and parse the config from disk.
        configXml = new ConfigXml(this);
        try {
            configXml.loadConfig();
        } catch (ConfigXml.OpenConfigException e) {
            mNotificationHandler.showCrashedNotification(R.string.config_read_failed, "applyCustomRunConditions:OpenConfigException");
            synchronized (mStateLock) {
                onServiceStateChange(State.ERROR);
            }
            stopSelf();
            return;
        }

        // Check if the folders are available from config.
        List<Folder> folders = configXml.getFolders();
        if (folders != null) {
            for (Folder folder : folders) {
                // LogV("applyCustomRunConditions: Processing config of folder(" + folder.label + ")");
                Boolean folderCustomSyncConditionsEnabled = mPreferences.getBoolean(
                    Constants.DYN_PREF_OBJECT_CUSTOM_SYNC_CONDITIONS(Constants.PREF_OBJECT_PREFIX_FOLDER + folder.id), false
                );
                if (folderCustomSyncConditionsEnabled) {
                    Boolean syncConditionsMet = runConditionMonitor.checkObjectSyncConditions(
                        Constants.PREF_OBJECT_PREFIX_FOLDER + folder.id
                    );
                    LogV("applyCustomRunConditions: f(" + folder.label + ")=" + (syncConditionsMet ? "1" : "0"));
                    if (folder.paused != !syncConditionsMet) {
                        configXml.setFolderPause(folder.id, !syncConditionsMet);
                        Log.d(TAG, "applyCustomRunConditions: f(" + folder.label + ")=" + (syncConditionsMet ? ">1" : ">0"));
                        configChanged = true;
                    }
                }
            }
        } else {
            Log.d(TAG, "applyCustomRunConditions: folders == null");
            return;
        }

        // Check if the devices are available from config.
        List<Device> devices = configXml.getDevices(false);
        if (devices != null) {
            for (Device device : devices) {
                // LogV("applyCustomRunConditions: Processing config of device(" + device.name + ")");
                Boolean deviceCustomSyncConditionsEnabled = mPreferences.getBoolean(
                    Constants.DYN_PREF_OBJECT_CUSTOM_SYNC_CONDITIONS(Constants.PREF_OBJECT_PREFIX_DEVICE + device.deviceID), false
                );
                if (deviceCustomSyncConditionsEnabled) {
                    Boolean syncConditionsMet = runConditionMonitor.checkObjectSyncConditions(
                        Constants.PREF_OBJECT_PREFIX_DEVICE + device.deviceID
                    );
                    LogV("applyCustomRunConditions: d(" + device.name + ")=" + (syncConditionsMet ? "1" : "0"));
                    if (device.paused != !syncConditionsMet) {
                        configXml.setDevicePause(device.deviceID, !syncConditionsMet);
                        Log.d(TAG, "applyCustomRunConditions: d(" + device.name + ")=" + (syncConditionsMet ? ">1" : ">0"));
                        configChanged = true;
                    }
                }
            }
        } else {
            Log.d(TAG, "applyCustomRunConditions: devices == null");
            return;
        }

        if (configChanged) {
            LogV("applyCustomRunConditions: Saving changed config ...");
            configXml.saveChanges();
        } else {
            LogV("applyCustomRunConditions: No action was necessary.");
        }
    }

    /**
     * Prepares to launch the syncthing binary.
     */
    private void launchStartupTask(SyncthingRunnable.Command srCommand) {
        if (mDestroyed) {
            // Work that outlived the service, such as an export: nobody would stop Syncthing again.
            Log.w(TAG, "launchStartupTask: The service is gone. Not starting.");
            return;
        }
        if (sImportInProgress) {
            // An export or a restore uses the configuration; it starts Syncthing when it ends.
            Log.w(TAG, "launchStartupTask: An export or a restore is running. Not starting now.");
            return;
        }
        synchronized (mStateLock) {
            if (mCurrentState != State.DISABLED && mCurrentState != State.INIT) {
                Log.e(TAG, "launchStartupTask: Wrong state " + mCurrentState + " detected. Cancelling.");
                return;
            }
        }

        // A config import whose rollback couldn't finish leaves a mix of old and new files.
        // Retry the rollback, and never start Syncthing on such a mix.
        if (ConfigImporter.isRollbackPending(getFilesDir())) {
            ConfigImporter.recoverInterruptedImport(getFilesDir(), mPreferences);
            if (ConfigImporter.isRollbackPending(getFilesDir())) {
                Log.e(TAG, "launchStartupTask: An interrupted config import could not be rolled back. Not starting.");
                mNotificationHandler.showCrashedNotification(R.string.config_read_failed, "launchStartupTask:importRollbackPending");
                synchronized (mStateLock) {
                    onServiceStateChange(State.ERROR);
                }
                stopSelf();
                return;
            }
        }

        mConfig = new ConfigXml(this);
        try {
            mConfig.loadConfig();
        } catch (ConfigXml.OpenConfigException e) {
            mNotificationHandler.showCrashedNotification(R.string.config_read_failed, "launchStartupTask:OpenConfigException");
            synchronized (mStateLock) {
                onServiceStateChange(State.ERROR);
            }
            stopSelf();
            return;
        }

        // Check if the SyncthingNative's configured webgui port is allocated by another app or process.
        Integer webGuiTcpPort = mConfig.getWebGuiBindPort();
        Boolean isWebUIPortListening = Util.isTcpPortListening(webGuiTcpPort);
        if (isWebUIPortListening) {
            // We shouldn't start SyncthingNative as we would wait forever for life signs on the configured port. (ANR)
            Log.e(TAG, "launchStartupTask: WebUI tcp port " + Integer.toString(webGuiTcpPort) + " unavailable. Second instance?");
            mNotificationHandler.showCrashedNotification(R.string.webui_tcp_port_unavailable, Integer.toString(webGuiTcpPort));
            LiveRunState.onFault();
            return;
        }

        onServiceStateChange(State.STARTING);

        if (mRestApi == null) {
            mRestApi = new RestApi(this, mConfig.getWebGuiUrl(), mConfig.getApiKey(),
                    this::onApiAvailable, () -> onServiceStateChange(mCurrentState));
            Log.i(TAG, "Web GUI will be available at " + mConfig.getWebGuiUrl());
        }

        // Check mSyncthingRunnable lifecycle and create singleton.
        if (mSyncthingRunnable != null || mSyncthingRunnableThread != null) {
            Log.e(TAG, "onStartupTaskCompleteListener: Syncthing binary lifecycle violated");
            return;
        }
        mSyncthingRunnable = new SyncthingRunnable(this, srCommand);

        /**
         * Check if an old syncthing instance is still running.
         * This happens after an in-place app upgrade. If so, end it.
         */
        Util.killProcess(Constants.FILENAME_SYNCTHING_BINARY);

        // Start the syncthing binary in a separate thread.
        Thread.UncaughtExceptionHandler syncthingRunnableThreadExceptionHandler = new Thread.UncaughtExceptionHandler() {
                public void uncaughtException(Thread syncthingRunnableThread, Throwable ex) {
                    Log.e(TAG, "mSyncthingRunnableThread: Uncaught exception [ExecutableNotFoundException]");
                    mNotificationHandler.showCrashedNotification(R.string.executable_not_found, Constants.FILENAME_SYNCTHING_BINARY);
                }
        };
        mSyncthingRunnableThread = new Thread(mSyncthingRunnable);
        mSyncthingRunnableThread.setUncaughtExceptionHandler(syncthingRunnableThreadExceptionHandler);
        mSyncthingRunnableThread.start();

        /**
         * Wait for the web-gui of the native syncthing binary to come online.
         *
         * In case the binary is to be stopped, also be aware that another thread could request
         * to stop the binary in the time while waiting for the GUI to become active. See the comment
         * for {@link SyncthingService#onDestroy} for details.
         */
        if (mPollWebGuiAvailableTask == null) {
            mPollWebGuiAvailableTask = new PollWebGuiAvailableTask(
                    this, mConfig.getWebGuiUrl(), mConfig.getApiKey(), result -> {
                Log.i(TAG, "Web GUI has come online at " + mConfig.getWebGuiUrl());
                if (mRestApi != null) {
                    mRestApi.readConfigFromRestApi();
                }
            }
            );
        }
    }

    /**
     * Called when {@link RestApi#checkReadConfigFromRestApiCompleted} detects
     * the RestApi class has been fully initialized.
     * UI stressing results in mRestApi getting null on simultaneous shutdown, so
     * we check it for safety.
     */
    private void onApiAvailable() {
        if (mRestApi == null) {
            Log.e(TAG, "onApiAvailable: Did we stop the binary during startup? mRestApi == null");
            return;
        }
        synchronized (mStateLock) {
            if (mCurrentState != State.STARTING) {
                Log.e(TAG, "onApiAvailable: Wrong state " + mCurrentState + " detected. Cancelling callback.");
                return;
            }
            onServiceStateChange(State.ACTIVE);
        }

        if (mEventProcessor == null) {
            mEventProcessor = new EventProcessor(SyncthingService.this, mRestApi);
            mEventProcessor.start();
        }
    }

    @Override
    public SyncthingServiceBinder onBind(Intent intent) {
        return mBinder;
    }

    /**
     * Stops the native binary.
     * Shuts down RunConditionMonitor instance.
     */
    @Override
    public void onDestroy() {
        Log.d(TAG, "onDestroy");
        mDestroyed = true;
        LiveRunState.removeListener(mRunStateListener);
        if (mRunConditionMonitor != null) {
            /**
             * Shut down the OnShouldRunChangedListener so we won't get interrupted by run
             * condition events that occur during shutdown.
             */
            mRunConditionMonitor.shutdown();
        }
        if (mNotificationHandler != null) {
            mNotificationHandler.setAppShutdownInProgress(true);
        }
        if (!mStoragePermissionGranted) {
            // If the storage permission got revoked, we did not start the binary and
            // are in State.INIT requiring an immediate shutdown of this service class.
            Log.i(TAG, "Shutting down syncthing binary due to missing storage permission.");
        }
        shutdown(State.DISABLED);
        LiveRunState.onServiceGone();
        super.onDestroy();
    }

    /**
     * Stop SyncthingNative and all helpers like event processor and api handler.
     * Sets {@link #mCurrentState} to newState.
     * Performs a synchronous shutdown of the native binary.
     * Synchronized, as an export and a restore call it off the main thread: a second caller waits
     * for the first stop to finish.
     */
    private synchronized void shutdown(State newState) {
        cancelDeferredShutdown();
        if (mCurrentState == State.STARTING && !mDestroyed) {
            Log.w(TAG, "Deferring shutdown until State.STARTING was left");
            mDeferredShutdown = () -> {
                shutdown(newState);
            };
            mHandler.postDelayed(mDeferredShutdown, 1000);
            return;
        }

        synchronized (mStateLock) {
            onServiceStateChange(newState);
        }

        if (mPollWebGuiAvailableTask != null) {
            mPollWebGuiAvailableTask.cancelRequestsAndCallback();
            mPollWebGuiAvailableTask = null;
        }

        if (mEventProcessor != null) {
            mEventProcessor.stop();
            mEventProcessor = null;
        }

        if (mNotificationHandler != null) {
            mNotificationHandler.cancelRestartNotification();
        }

        if (mSyncthingRunnable != null) {
            mSyncthingRunnable.stopRequested = true;
        }

        if (mRestApi != null) {
            if (mSyncthingRunnable != null) {
                mRestApi.shutdown();
            }
            mRestApi = null;
        }

        if (mSyncthingRunnable != null) {
            Util.killProcess(Constants.FILENAME_SYNCTHING_BINARY);
            if (mSyncthingRunnableThread != null) {
                LogV("Waiting for mSyncthingRunnableThread to finish after killProcess(Syncthing) ...");
                try {
                    mSyncthingRunnableThread.join();
                } catch (InterruptedException e) {
                    Log.w(TAG, "mSyncthingRunnableThread InterruptedException");
                }
                Log.d(TAG, "Finished mSyncthingRunnableThread.");
                mSyncthingRunnableThread = null;
            }
            mSyncthingRunnable = null;
        }
    }

    private void cancelDeferredShutdown() {
        if (mDeferredShutdown != null) {
            mHandler.removeCallbacks(mDeferredShutdown);
            mDeferredShutdown = null;
        }
    }

    public @Nullable
    RestApi getApi() {
        return mRestApi;
    }

    /**
     * Force re-evaluating run conditions immediately e.g. after
     * preferences were modified by {@link ../activities/SettingsActivity#onStop}.
     */
    public void evaluateRunConditions() {
        if (mRunConditionMonitor == null) {
            return;
        }
        Log.d(TAG, "Forced re-evaluating run conditions ...");
        mRunConditionMonitor.updateShouldRunDecision();
    }

    /**
     * Register a listener for the syncthing API state changing.
     * The listener is called immediately with the current state, and again whenever the state
     * changes. The call is always from the GUI thread.
     *
     * @see #unregisterOnServiceStateChangeListener
     */
    public void registerOnServiceStateChangeListener(OnServiceStateChangeListener listener) {
        /**
         * Initially send the current state to the new subscriber to make sure it doesn't stay
         * in undefined state forever until the state next change occurs.
         */
        listener.onServiceStateChange(mCurrentState);
        mOnServiceStateChangeListeners.add(listener);
    }

    /**
     * Unregisters a previously registered listener.
     *
     * @see #registerOnServiceStateChangeListener
     */
    public void unregisterOnServiceStateChangeListener(OnServiceStateChangeListener listener) {
        mOnServiceStateChangeListeners.remove(listener);
    }

    /**
     * Called to notify listeners of an API change.
     */
    /**
     * Syncthing is not running in {@code state}: DISABLED and ERROR, and INIT, which a restart
     * and the HTTPS certificate rollback stop to.
     */
    static boolean isStopped(State state) {
        return state != State.STARTING && state != State.ACTIVE;
    }

    private void onServiceStateChange(State newState) {
        if (newState == mCurrentState) {
            Log.d(TAG, "onServiceStateChange: Called with unchanged state " + newState);
            return;
        }
        Log.i(TAG, "onServiceStateChange: from " + mCurrentState + " to " + newState);
        mCurrentState = newState;
        if (!mDestroyed) {
            LiveRunState.onServiceState(newState);
        }
        RunConditionMonitor monitor = mRunConditionMonitor;
        if (monitor != null && isStopped(newState)) {
            // Folders and devices are not checked while Syncthing is stopped (spec R09).
            monitor.clearObjectHolds();
        }
        mHandler.post(() -> {
            mNotificationHandler.updatePersistentNotification(this);
            Iterator<OnServiceStateChangeListener> it = mOnServiceStateChangeListeners.iterator();
            while (it.hasNext()) {
                OnServiceStateChangeListener listener = it.next();
                if (listener != null) {
                    listener.onServiceStateChange(mCurrentState);
                } else {
                    it.remove();
                }
            }
        });
    }

    public State getCurrentState() {
        return mCurrentState;
    }

    public NotificationHandler getNotificationHandler() {
        return mNotificationHandler;
    }

    public String getRunDecisionExplanation() {
        if (mRunConditionMonitor != null) {
            return mRunConditionMonitor.getRunDecisionExplanation();
        }

        // mRunConditionMonitor == null
        return getResources().getString(R.string.reason_run_condition_monitor_not_instantiated);
    }

    /**
     * Get backup zip file.
     * Default: /storage/emulated0/backups/syncthing/config.zip
     */
    public File getBackupZipFile() {
        String defaultPath = "backups/syncthing/config.zip";
        String relPathToZip = mPreferences.getString(Constants.PREF_BACKUP_REL_PATH_TO_ZIP, defaultPath);
        // NOTE: somehow we get empty string from the prefs, which crashes the app, use default when that happens
        // TODO: figure out where the empty string is coming from and fix that
        if (relPathToZip.isEmpty()) {
            relPathToZip = defaultPath;
        }
        return new File(Environment.getExternalStorageDirectory(), relPathToZip);
    }

    /**
     * Exports the local config and keys to {@link Constants#EXPORT_PATH}.
     *
     * Test with Android Virtual Device using emulator.
     * cls & adb shell su 0 "ls -a -l -R /data/data/${applicationId}/files; echo === SDCARD ===; ls -a -l -R /storage/emulated/0/backups/syncthing"
     *
     */
    public boolean exportConfig() {
        return exportConfigResult() == ConfigResult.Done.INSTANCE;
    }

    /**
     * Same as {@link #exportConfig()}, but says why an export failed and remembers the outcome
     * for the backup screen (spec ui-design R31, R32).
     */
    public ConfigResult exportConfigResult() {
        // One manual export or restore at a time, and no automatic backup beside it (spec R14).
        Throwable[] cause = new Throwable[1];
        Boolean ok = AutoBackupGate.runManualOperation(() -> exportConfigGated(cause), null);
        if (ok == null) {
            Log.w(TAG, "exportConfig: another export or restore is running; nothing changed");
            return new ConfigResult.Failed(null);
        }
        long now = System.currentTimeMillis();
        if (ok) {
            AutoBackupPrefs.recordExportSuccess(mPreferences, now);
            return ConfigResult.Done.INSTANCE;
        }
        File folder = getBackupZipFile().getParentFile();
        // No cause: Syncthing could not be stopped, so nothing was written and the folder is not to blame.
        FailureReason reason = cause[0] == null ? null : ConfigResults.classify(
                cause[0],
                PermissionUtil.haveStoragePermission(this),
                folder != null && folder.canWrite(),
                folder != null ? folder.getUsableSpace() : 0L);
        AutoBackupPrefs.recordManualFailure(mPreferences, now, ManualOp.EXPORT, reason);
        return new ConfigResult.Failed(reason);
    }

    private boolean exportConfigGated(Throwable[] cause) {
        try {
            return holdAndStop("exportConfig") && writeExport(cause);
        } finally {
            releaseHold();
        }
    }

    /** Writes the export file. Syncthing is stopped and nothing starts it meanwhile. */
    private boolean writeExport(Throwable[] cause) {
        Boolean failSuccess = true;
        Log.d(TAG, "exportConfig BEGIN");

        // Create export dir if non-existant.
        File targetZip = getBackupZipFile();
        targetZip.getParentFile().mkdirs();

        // Export SharedPreferences.
        File sharedPreferencesFile = Constants.getSharedPrefsFile(this);
        try {
            ConfigArchive.writePrefs(mPreferences.getAll(), sharedPreferencesFile);
        } catch (IOException e) {
            Log.e(TAG, "exportConfig: Failed to export SharedPreferences", e);
            if (cause[0] == null) cause[0] = e;
            failSuccess = false;
        }

        // Make a list of files to backup.
        List<File> includePaths = Arrays.asList(
            Constants.getConfigFile(this),

            Constants.getPrivateKeyFile(this),
            Constants.getPublicKeyFile(this),

            Constants.getHttpsCertFile(this),
            Constants.getHttpsKeyFile(this),

            Constants.getSharedPrefsFile(this),

            Constants.getIndexDbFolder(this)
        );

        // If user set one, apply a password and encrypt the zip file.
        String zipEncryptionPassword = mPreferences.getString(Constants.PREF_BACKUP_PASSWORD, "");

        // Compress files to zip file.
        try {
            // Without the settings copy, the previous export is the better one to keep.
            if (failSuccess) {
                ConfigArchive.writeZip(targetZip, includePaths, zipEncryptionPassword);
            }

            if (sharedPreferencesFile.exists()) {
                sharedPreferencesFile.delete();
            }
        } catch (Exception e) {
            Log.w(TAG, "exportConfig: Failed to export config, " + e.getMessage());
            if (cause[0] == null) cause[0] = e;
            failSuccess = false;
        }
        Log.d(TAG, "exportConfig END");
        return failSuccess;
    }

    /**
     * Imports config and keys from {@link Constants#EXPORT_PATH}.
     *
     * Test with Android Virtual Device using emulator.
     * cls & adb shell su 0 "ls -a -l -R /data/data/${applicationId}/files; echo === SDCARD ===; ls -a -l -R /storage/emulated/0/backups/syncthing"
     *
     * @return True if the import was successful, false otherwise (eg if files aren't found).
     */
    public boolean importConfig() {
        String password = mPreferences.getString(Constants.PREF_BACKUP_PASSWORD, "");
        return restoreConfigFrom(getBackupZipFile(), password) == ConfigResult.Done.INSTANCE;
    }

    /**
     * Restores the configuration from the given archive with the given password and says why it
     * failed (spec ui-design R31, R32). A restore from the export file records its own result.
     * After a restore the entered password becomes the backup password when none was set
     * (spec auto-config-backup R17).
     */
    public ConfigResult restoreConfigFrom(File zip, String password) {
        boolean exportFile = zip.equals(getBackupZipFile());
        if (!haveStorageAccess()) {
            // Storage access can be taken away while the app runs (spec ui-design R32).
            Log.e(TAG, "importConfig: no storage access; nothing changed");
            ConfigResult noAccess = new ConfigResult.Failed(FailureReason.NO_STORAGE_ACCESS);
            if (exportFile) {
                ConfigResults.recordRestoreFromFile(mPreferences, System.currentTimeMillis(), noAccess);
            }
            return noAccess;
        }
        // One manual export or restore at a time, and no automatic backup beside it (spec R14).
        ConfigResult result = AutoBackupGate.runManualOperation(
                () -> restoreFromPrivateCopy(zip, password, exportFile), null);
        if (result == null) {
            Log.w(TAG, "importConfig: another export or restore is running; nothing changed");
            return new ConfigResult.Failed(null);
        }
        if (exportFile) {
            ConfigResults.recordRestoreFromFile(mPreferences, System.currentTimeMillis(), result);
        }
        return result;
    }

    /** Whether the app may read shared storage now; a test can answer for the platform. */
    protected boolean haveStorageAccess() {
        return PermissionUtil.haveStoragePermission(this);
    }

    /**
     * The gated part of {@link #restoreConfigFrom}. Every check and the extraction read one
     * private copy of {@code zip}: the original sits in shared storage, where another app or a
     * synced device could replace it after the checks (spec auto-config-backup R17).
     */
    private ConfigResult restoreFromPrivateCopy(File zip, String password, boolean exportFile) {
        File copy;
        try {
            copy = RestoreSources.privateCopy(zip, new File(getCacheDir(), RESTORE_COPY_DIR));
        } catch (IOException e) {
            Log.e(TAG, "importConfig: cannot copy the backup into the app's cache, " + e.getMessage());
            return new ConfigResult.Failed(ConfigImporter.extractFailureReason(e));
        }
        // No copy for a missing file: the check reports it on the original path.
        File source = copy != null ? copy : zip;
        try {
            // The app writes automatic backups encrypted only, and exports encrypted while a
            // password is set: an unencrypted or partly encrypted one is refused (spec R17).
            boolean passwordSet = !mPreferences.getString(Constants.PREF_BACKUP_PASSWORD, "").isEmpty();
            FailureReason refused = RestoreSources.refusalReason(source, exportFile, passwordSet);
            if (refused != null) {
                Log.e(TAG, "importConfig: the " + (exportFile ? "export file" : "automatic backup")
                        + " is refused, as it is not fully encrypted: " + refused);
                return new ConfigResult.Failed(refused);
            }
            // An unencrypted export file opens with no password (none is set, see above).
            String openPassword = RestoreSources.openPassword(source, password, exportFile);
            // Decided before the import, so it lands in the same commit as the restored settings.
            String keepPassword = RestorePassword.keep(
                    openPassword, mPreferences.getString(Constants.PREF_BACKUP_PASSWORD, ""));
            return importConfigGated(source, openPassword, keepPassword);
        } finally {
            if (copy != null && !copy.delete()) {
                Log.w(TAG, "importConfig: could not delete " + copy);
            }
        }
    }

    /** How long an export or a restore waits for a Syncthing start to finish, and how often it looks. */
    private static final long STARTING_WAIT_MS = 60_000;
    private static final long STARTING_POLL_MS = 200;

    /** How long an export or a restore waits for the main thread to set its hold. */
    private static final long HOLD_WAIT_MS = 10_000;

    /**
     * Sets the hold ({@code sImportInProgress}) of an export or a restore on the main thread,
     * where every start checks it, and waits until it is set. Returns false when the main thread
     * does not run the request within {@code timeoutMs}; the hold may still be set later, and
     * {@link #releaseHold}, posted after it, ends it. A destroyed service sets none: by then a
     * newer one may run Syncthing.
     */
    boolean holdStartsOnMainThread(long timeoutMs) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            sImportInProgress = true;
            return true;
        }
        CountDownLatch held = new CountDownLatch(1);
        new Handler(Looper.getMainLooper()).post(() -> {
            if (!mDestroyed) {
                sImportInProgress = true;
            }
            held.countDown();
        });
        try {
            return held.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    /** A condition {@link #waitUntil} checks; java.util.function needs API 24. */
    interface Condition {
        boolean holds();
    }

    /**
     * Waits until {@code done} holds, looking every {@code pollMs}. Returns false when it still
     * does not hold after {@code timeoutMs}, or when the thread is interrupted.
     */
    static boolean waitUntil(Condition done, long timeoutMs, long pollMs) {
        long deadline = System.nanoTime() + timeoutMs * 1_000_000L;
        while (!done.holds()) {
            if (System.nanoTime() - deadline >= 0) {
                return false;
            }
            try {
                Thread.sleep(pollMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return true;
    }

    /**
     * Stops Syncthing and holds it stopped, for an export or a restore. Decisions wait from here
     * until {@link #releaseHold}, which must follow whatever this returns. Returns false when
     * Syncthing could not be stopped, or when this service is gone; all is then left as it is.
     */
    private boolean holdAndStop(String caller) {
        // Every start runs on the main thread, from its hold check up to State.STARTING, so
        // the hold is set there: a start already under way reaches STARTING first, any later
        // one sees the hold (SPEC:auto-config-backup:R17).
        if (!holdStartsOnMainThread(HOLD_WAIT_MS)) {
            Log.e(TAG, caller + ": the main thread did not answer; nothing changed");
            return false;
        }
        // A run-condition change just before can leave Syncthing starting. A shutdown then only
        // schedules itself for later, and the files would be used beside the starting binary:
        // wait the start out (SPEC:auto-config-backup:R17). The callers run this off the main
        // thread.
        if (!waitUntil(() -> mCurrentState != State.STARTING, STARTING_WAIT_MS, STARTING_POLL_MS)) {
            Log.e(TAG, caller + ": Syncthing is still starting; nothing changed");
            return false;
        }
        if (mDestroyed) {
            Log.w(TAG, caller + ": the app was closed before this could begin; nothing changed");
            return false;
        }
        // Also when it reads DISABLED: a stop on the main thread sets that first and may still run.
        shutdown(State.DISABLED);
        return true;
    }

    /**
     * Ends the hold, and lets the service that lives now, this one or a newer one, decide again.
     * Posted after the decisions that restored prefs queued, so it decides with all of them.
     */
    private static void releaseHold() {
        new Handler(Looper.getMainLooper()).post(() -> {
            if (!sImportInProgress) {
                // Never set, as the service was gone by then: no decision has waited.
                return;
            }
            sImportInProgress = false;
            SyncthingService service = sLatest.get();
            if (service != null && !service.mDestroyed) {
                service.decideAfterHold();
            }
        });
    }

    /** Does what the run conditions now ask for, with the configuration as it now is. */
    private void decideAfterHold() {
        // A restore clears the settings, and Android reports no removed key by its name, so
        // the monitor's listener misses a force choice that went away.
        LiveRunState.onForceChoice(mPreferences.getInt(Constants.PREF_BTNSTATE_FORCE_START_STOP,
                Constants.BTNSTATE_NO_FORCE_START_STOP));
        if (mRunConditionMonitor != null) {
            mRunConditionMonitor.updateShouldRunDecision();
        }
        // The re-decision tells a changed decision only, so one made during the hold is
        // carried out here.
        if (!mLastDeterminedShouldRun) {
            shutdown(State.DISABLED);
        } else if (isStopped(mCurrentState)) {
            launchStartupTask(SyncthingRunnable.Command.main);
        }
    }

    private ConfigResult importConfigGated(File zipFilePath, String zipEncryptionPassword,
                                           String keepPassword) {
        Log.d(TAG, "importConfig PRECHECK");

        // Check the ZIP exists, matches the password setting, holds the required files and decrypts.
        List<String> requiredEntries = Arrays.asList(
            Constants.CONFIG_FILE,

            Constants.PRIVATE_KEY_FILE,
            Constants.PUBLIC_KEY_FILE
        );
        ConfigArchive.Check check = ConfigArchive.check(zipFilePath, zipEncryptionPassword, requiredEntries, this.getCacheDir());
        if (check != ConfigArchive.Check.OK) {
            Log.e(TAG, "importConfig: Precheck failed: " + check);
            Boolean encrypted = check == ConfigArchive.Check.CANNOT_OPEN
                    ? RestoreSources.isEncrypted(zipFilePath) : null;
            return ConfigResults.fromRestoreCheck(check, encrypted);
        }

        // Extract and check the whole archive while Syncthing keeps running; nothing live changes.
        ConfigImporter.Staged staged;
        try {
            staged = ConfigImporter.stage(zipFilePath, zipEncryptionPassword, getFilesDir());
        } catch (ConfigImporter.ImportException e) {
            for (String problem : e.problems) {
                Log.e(TAG, "importConfig: " + problem);
            }
            return new ConfigResult.Failed(e.reason);
        }

        // Shutdown SyncthingNative. From here until the end, decisions (the restored prefs bring
        // one per changed key) wait, so nothing starts while files are swapped and cleaned up.
        Log.d(TAG, "importConfig BEGIN");
        boolean success = false;
        try {
            if (!holdAndStop("importConfig")) {
                return new ConfigResult.Failed(null);
            }

            // Finish any earlier rollback first; commit refuses to run while one is pending.
            if (ConfigImporter.isRollbackPending(getFilesDir())) {
                ConfigImporter.recoverInterruptedImport(getFilesDir(), mPreferences);
            }

            // Swap the staged files in; on any failure the previous configuration is put back.
            try {
                ConfigImporter.commit(staged, getFilesDir(), mPreferences, File::renameTo, keepPassword);
                success = true;
            } catch (ConfigImporter.ImportException e) {
                Log.e(TAG, "importConfig: " + e.getMessage() + ". The previous configuration was restored.");
                success = false;
            }

            if (success) {
                try {
                    cleanupImportedFolderDatabases();
                } catch (Exception e) {
                    Log.e(TAG, "importConfig: Failed to cleanup invalid folder databases", e);
                }
            }
        } finally {
            // Start syncthing again if run conditions apply, with the imported or the restored
            // config. In a finally, so the hold always ends.
            releaseHold();
            // The unpacked archive holds the private key. Gone already unless the restore gave up.
            ConfigImporter.deleteQuietly(staged.dir);
        }
        return success ? ConfigResult.Done.INSTANCE : new ConfigResult.Failed(null);
    }

    /**
     * Backstop timeout for {@link #verifyRestartAndRollback} in case the state machine never reaches
     * a terminal state (e.g. the binary crashed via a path that doesn't transition to ERROR).
     */
    private static final long HTTPS_CERT_VERIFY_TIMEOUT_MS = 30000;

    /**
     * Replaces the Web GUI HTTPS certificate and key with the supplied PEM bytes, then restarts
     * Syncthing so the new files take effect. If the restart fails to bring the Web GUI back online,
     * the previous certificate and key are restored automatically.
     *
     * The bytes are expected to already be validated (see {@link com.nutomic.syncthingandroid.util.CertificateValidator}).
     * The whole start/stop lifecycle is marshalled onto the main thread because the binary
     * orchestration fields are only safe to touch there.
     */
    public void replaceHttpsCertificate(byte[] certPem, byte[] keyPem,
                                        OnHttpsCertReplaceResultListener listener) {
        mHandler.post(() -> doReplaceHttpsCertificate(certPem, keyPem, listener));
    }

    /**
     * Deletes the user-supplied HTTPS certificate/key so Syncthing regenerates a fresh self-signed
     * certificate at the next start, then restarts (with rollback on failure).
     */
    public void resetHttpsCertificate(OnHttpsCertReplaceResultListener listener) {
        mHandler.post(() -> doResetHttpsCertificate(listener));
    }

    /**
     * Holds automatic backups off from now until {@code listener} gets the result, so none
     * captures a half-written or mismatched HTTPS pair (Syncthing may also rewrite the pair as it
     * restarts), then records the change so the next backup holds the new pair.
     */
    private OnHttpsCertReplaceResultListener holdBackupsUntilDone(OnHttpsCertReplaceResultListener listener) {
        AutoBackupGate.beginManualOperation();
        final AtomicBoolean released = new AtomicBoolean();
        return (result, detail) -> {
            if (released.compareAndSet(false, true)) {
                AutoBackupGate.endManualOperation();
                AutoBackupScheduler.noteChange(this, Clock.SYSTEM);
            }
            listener.onResult(result, detail);
        };
    }

    private void doReplaceHttpsCertificate(byte[] certPem, byte[] keyPem,
                                           OnHttpsCertReplaceResultListener caller) {
        // shutdown() defers while STARTING; wait it out so our file writes don't race the binary.
        if (mCurrentState == State.STARTING) {
            mHandler.postDelayed(() -> doReplaceHttpsCertificate(certPem, keyPem, caller), 1000);
            return;
        }
        final OnHttpsCertReplaceResultListener listener = holdBackupsUntilDone(caller);

        final File certFile = Constants.getHttpsCertFile(this);
        final File keyFile = Constants.getHttpsKeyFile(this);

        // Stop the binary so it releases the cert/key before we overwrite them.
        if (mCurrentState != State.DISABLED) {
            shutdown(State.DISABLED);
        }

        final File certBak = backupFile(certFile);
        final File keyBak = backupFile(keyFile);

        try {
            writeBytesAtomic(certFile, certPem);
            writeBytesAtomic(keyFile, keyPem);
            restrictToOwner(keyFile);
        } catch (IOException e) {
            Log.e(TAG, "doReplaceHttpsCertificate: Failed to write new cert/key", e);
            restoreFile(certBak, certFile);
            restoreFile(keyBak, keyFile);
            if (mLastDeterminedShouldRun) {
                launchStartupTask(SyncthingRunnable.Command.main);
            }
            listener.onResult(HttpsCertReplaceResult.FAILED, e.getMessage());
            return;
        }

        // Captured before the restart so we can tell afterwards whether syncthing is actually serving
        // what we wrote, or replaced it with a self-signed certificate of its own.
        final String expectedFingerprint = CertificateValidator.leafFingerprint(certPem);
        applyCertChangeWithVerify(certFile, keyFile, certBak, keyBak, expectedFingerprint, listener);
    }

    private void doResetHttpsCertificate(OnHttpsCertReplaceResultListener caller) {
        if (mCurrentState == State.STARTING) {
            mHandler.postDelayed(() -> doResetHttpsCertificate(caller), 1000);
            return;
        }
        final OnHttpsCertReplaceResultListener listener = holdBackupsUntilDone(caller);

        final File certFile = Constants.getHttpsCertFile(this);
        final File keyFile = Constants.getHttpsKeyFile(this);

        if (mCurrentState != State.DISABLED) {
            shutdown(State.DISABLED);
        }

        final File certBak = backupFile(certFile);
        final File keyBak = backupFile(keyFile);
        // Removing the files makes syncthing generate a fresh self-signed certificate at startup.
        deleteQuietly(certFile);
        deleteQuietly(keyFile);

        // No expected fingerprint: regenerating is the whole point here, so any certificate syncthing
        // comes up with is the right one.
        applyCertChangeWithVerify(certFile, keyFile, certBak, keyBak, null, listener);
    }

    private void applyCertChangeWithVerify(File certFile, File keyFile,
                                           @Nullable File certBak, @Nullable File keyBak,
                                           @Nullable String expectedFingerprint,
                                           OnHttpsCertReplaceResultListener listener) {
        if (mLastDeterminedShouldRun) {
            verifyRestartAndRollback(certFile, keyFile, certBak, keyBak, expectedFingerprint, listener);
        } else {
            // Not currently meant to run; the new files will take effect on next start.
            deleteQuietly(certBak);
            deleteQuietly(keyBak);
            listener.onResult(HttpsCertReplaceResult.SUCCESS_PENDING_START, null);
        }
    }

    /**
     * Restarts the binary and watches the service state: failure on ERROR / an abnormal
     * STARTING&rarr;DISABLED transition (crashed binary) / a watchdog timeout.
     *
     * Reaching ACTIVE is necessary but <b>not sufficient</b>. When syncthing cannot load the cert/key
     * pair it does not fail — it generates a fresh self-signed certificate, overwrites the files, and
     * starts normally (see {@code lib/api/api.go} {@code getListener}). So success additionally
     * requires the certificate on disk to still be the one we wrote, identified by
     * {@code expectedFingerprint}.
     *
     * On any failure the backed-up cert/key are restored and a known-good instance is brought back up.
     */
    private void verifyRestartAndRollback(File certFile, File keyFile,
                                          @Nullable File certBak, @Nullable File keyBak,
                                          @Nullable String expectedFingerprint,
                                          OnHttpsCertReplaceResultListener listener) {
        final boolean[] resolved = {false};
        final boolean[] sawStarting = {false};
        final OnServiceStateChangeListener[] verifyListener = new OnServiceStateChangeListener[1];
        final Runnable[] watchdog = new Runnable[1];
        final HttpsCertReplaceResult[] failureReason = {HttpsCertReplaceResult.FAILED_NOT_ONLINE};

        final Runnable finishFailure = () -> {
            // Stop first, then restore. In the FAILED_CERT_REJECTED case syncthing is running and
            // serving a certificate that differs from the file on disk; restoring the file underneath
            // a live instance would leave ApiRequest pinning against a certificate that is not the one
            // being served, so any request in that window fails.
            if (mCurrentState != State.DISABLED && mCurrentState != State.INIT) {
                shutdown(State.INIT);
            }
            restoreFile(certBak, certFile);
            restoreFile(keyBak, keyFile);
            // Bring the previous, known-good certificate back online.
            launchStartupTask(SyncthingRunnable.Command.main);
            listener.onResult(failureReason[0], null);
        };
        final Runnable finishSuccess = () -> {
            if (expectedFingerprint != null && !certFileHasFingerprint(certFile, expectedFingerprint)) {
                Log.w(TAG, "verifyRestartAndRollback: Syncthing replaced the supplied certificate " +
                        "with a generated one; rolling back.");
                failureReason[0] = HttpsCertReplaceResult.FAILED_CERT_REJECTED;
                finishFailure.run();
                return;
            }
            deleteQuietly(certBak);
            deleteQuietly(keyBak);
            listener.onResult(HttpsCertReplaceResult.SUCCESS, null);
        };

        watchdog[0] = () -> {
            if (resolved[0]) {
                return;
            }
            resolved[0] = true;
            unregisterOnServiceStateChangeListener(verifyListener[0]);
            if (mCurrentState == State.ACTIVE) {
                finishSuccess.run();
            } else {
                finishFailure.run();
            }
        };

        verifyListener[0] = (state) -> {
            if (resolved[0]) {
                return;
            }
            if (state == State.STARTING) {
                sawStarting[0] = true;
                return;
            }
            final boolean success = (state == State.ACTIVE);
            final boolean failure = (state == State.ERROR) || (sawStarting[0] && state == State.DISABLED);
            if (!success && !failure) {
                return;
            }
            resolved[0] = true;
            mHandler.removeCallbacks(watchdog[0]);
            // Defer unregister + lifecycle work out of onServiceStateChange's listener iteration.
            mHandler.post(() -> {
                unregisterOnServiceStateChangeListener(verifyListener[0]);
                if (success) {
                    finishSuccess.run();
                } else {
                    finishFailure.run();
                }
            });
        };

        // registerOnServiceStateChangeListener replays the current state (DISABLED) synchronously;
        // that is ignored because sawStarting is still false.
        registerOnServiceStateChangeListener(verifyListener[0]);
        mHandler.postDelayed(watchdog[0], HTTPS_CERT_VERIFY_TIMEOUT_MS);
        launchStartupTask(SyncthingRunnable.Command.main);
    }

    /**
     * Whether the certificate currently on disk is the one identified by {@code expected}. A missing
     * or unreadable file counts as "not it", which routes to the rollback path.
     */
    private boolean certFileHasFingerprint(File certFile, String expected) {
        try {
            return expected.equals(CertificateValidator.leafFingerprint(Files.toByteArray(certFile)));
        } catch (IOException e) {
            Log.w(TAG, "certFileHasFingerprint: Failed to read " + certFile.getName(), e);
            return false;
        }
    }

    @Nullable
    private File backupFile(File file) {
        if (!file.exists()) {
            return null;
        }
        File bak = new File(file.getParentFile(), file.getName() + ".bak");
        deleteQuietly(bak);
        if (file.renameTo(bak)) {
            return bak;
        }
        Log.w(TAG, "backupFile: Failed to back up " + file.getName());
        return null;
    }

    private void restoreFile(@Nullable File bak, File target) {
        if (bak == null || !bak.exists()) {
            return;
        }
        deleteQuietly(target);
        if (!bak.renameTo(target)) {
            Log.w(TAG, "restoreFile: Failed to restore " + target.getName());
        }
    }

    private void deleteQuietly(@Nullable File file) {
        if (file != null && file.exists() && !file.delete()) {
            Log.w(TAG, "deleteQuietly: Failed to delete " + file.getName());
        }
    }

    private void writeBytesAtomic(File target, byte[] data) throws IOException {
        File tmp = new File(target.getParentFile(), target.getName() + ".tmp");
        try (FileOutputStream fos = new FileOutputStream(tmp)) {
            fos.write(data);
            fos.flush();
            fos.getFD().sync();
        }
        if (!tmp.renameTo(target)) {
            deleteQuietly(tmp);
            throw new IOException("Failed to rename " + tmp.getName() + " to " + target.getName());
        }
    }

    private void restrictToOwner(File file) {
        // Mirror syncthing core, which writes the HTTPS key with 0600 permissions.
        file.setReadable(false, false);
        file.setReadable(true, true);
        file.setWritable(false, false);
        file.setWritable(true, true);
        file.setExecutable(false, false);
    }

    private void cleanupImportedFolderDatabases() {
        ConfigXml configXml = new ConfigXml(this);
        try {
            configXml.loadConfig();
        } catch (ConfigXml.OpenConfigException e) {
            Log.w(TAG, "importConfig: Unable to parse imported config for DB cleanup");
            return;
        }

        final List<Folder> folders = configXml.getFolders();
        if (folders == null || folders.isEmpty()) {
            return;
        }

        for (Folder folder : folders) {
            if (folder == null || folder.id == null || folder.id.isEmpty()) {
                continue;
            }

            final String folderPathValue = folder.path;
            final File folderPath = (folderPathValue == null || folderPathValue.isEmpty())
                    ? null
                    : new File(folderPathValue);
            final boolean folderPathMissing = folderPath == null || !folderPath.isDirectory();

            String markerName = folder.markerName;
            if (markerName == null || markerName.isEmpty()) {
                markerName = Constants.FILENAME_STFOLDER;
            }
            final boolean markerMissing = folderPathMissing || !new File(folderPath, markerName).exists();

            if (folderPathMissing || markerMissing) {
                Log.i(TAG, "importConfig: Folder path or marker missing for folder id \"" + folder.id + "\". Resetting Syncthing database.");
                new SyncthingRunnable(this, SyncthingRunnable.Command.resetdatabase).run();
                break;
            }
        }
    }

    private void LogV(String logMessage) {
        if (ENABLE_VERBOSE_LOG) {
            Log.v(TAG, logMessage);
        }
    }
}
