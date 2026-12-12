package com.shivankar.organiseeverything.work;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

/** Registers the periodic scan. */
public final class ScanScheduler {

    @VisibleForTesting
    public static final String UNIQUE_WORK_NAME = "periodic-sms-scan";

    /**
     * Six hours, matching {@code SmsScanner.LOOKBACK_MILLIS} — but the two do
     * not have to agree for the app to be correct, and it is worth saying why.
     * The lookback is measured back from {@code lastScannedAt}, not from now,
     * so a run that Doze delays by ten hours still re-reads from six hours
     * before the last successful scan and covers the whole gap. The interval
     * decides how promptly a message is noticed, not whether it is noticed.
     */
    @VisibleForTesting
    public static final long INTERVAL_HOURS = 6;

    private ScanScheduler() {
    }

    /**
     * Idempotent. {@code KEEP} rather than {@code UPDATE} because it states
     * the intent exactly: if the scan is already registered, leave it alone.
     *
     * <p>The worry that prompted the choice was that re-registering on every
     * process start would keep pushing the next run further out, so that on a
     * phone its owner picks up regularly the periodic scan would never fire —
     * and the bug would be invisible, because the foreground scan keeps the
     * list looking current.
     *
     * <p>That worry turns out not to apply to {@code UPDATE} on WorkManager
     * 2.12. Measured: enqueueing the identical request a second time leaves
     * both the work id and {@code getNextScheduleTimeMillis()} untouched. The
     * policy that really did cancel and recreate was the old {@code REPLACE}.
     * {@code KEEP} is kept anyway as the narrower instruction — the
     * equivalence is a property of today's implementation, not a promise —
     * but the honest reason is clarity, not a bug being averted.
     */
    public static void ensureScheduled(@NonNull Context context) {
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                ScanWorker.class, INTERVAL_HOURS, TimeUnit.HOURS)
                .build();

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request);
    }
}
