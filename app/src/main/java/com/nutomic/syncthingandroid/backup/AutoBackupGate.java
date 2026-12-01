package com.nutomic.syncthingandroid.backup;

import com.nutomic.syncthingandroid.util.ConfigImporter;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Holds the automatic backup back while a manual export or import runs, or while an
 * import's rollback is unfinished (spec R14).
 */
public final class AutoBackupGate {

    private static final AtomicInteger sManualOperations = new AtomicInteger();
    /** Counts every manual operation ever begun, so a run can tell one started meanwhile. */
    private static final AtomicInteger sGeneration = new AtomicInteger();
    /** Set while a manual export or restore runs through {@link #runManualOperation}. */
    private static final AtomicBoolean sExclusive = new AtomicBoolean();

    private AutoBackupGate() {
    }

    public static void beginManualOperation() {
        sGeneration.incrementAndGet();
        sManualOperations.incrementAndGet();
    }

    /** A manual export or restore. */
    public interface ManualOperation<T> {
        T run();
    }

    /**
     * Runs {@code op} as a manual operation and returns its result. Only one runs at a time:
     * while one runs, another returns {@code busy} at once without running.
     */
    public static <T> T runManualOperation(ManualOperation<T> op, T busy) {
        if (!sExclusive.compareAndSet(false, true)) {
            return busy;
        }
        beginManualOperation();
        try {
            return op.run();
        } finally {
            endManualOperation();
            sExclusive.set(false);
        }
    }

    public static int generation() {
        return sGeneration.get();
    }

    public static void endManualOperation() {
        sManualOperations.decrementAndGet();
    }

    public static boolean isBlocked(File filesDir) {
        return sManualOperations.get() > 0 || ConfigImporter.isRollbackPending(filesDir);
    }
}
