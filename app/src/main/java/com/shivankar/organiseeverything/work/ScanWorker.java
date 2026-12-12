package com.shivankar.organiseeverything.work;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.shivankar.organiseeverything.data.ExpenseRepository;
import com.shivankar.organiseeverything.data.sms.ScanResult;

/**
 * The periodic scan.
 *
 * <p>Until this existed the entire schedule was {@code onResume()} on the
 * expenses tab, so a message only became an expense if the user happened to
 * open the app. That is a poor arrangement for something whose whole job is
 * to notice things without being asked.
 *
 * <p>Nothing here reaches the network, because the app holds no
 * {@code INTERNET} permission and this changes nothing about that. The work is
 * a content-provider query against the local inbox and some inserts into a
 * local database.
 */
public class ScanWorker extends Worker {

    private static final String TAG = "ScanWorker";

    public ScanWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    /**
     * Runs to completion before returning, which is the point of extending
     * {@link Worker} rather than a listenable worker: WorkManager may stop the
     * process as soon as {@code doWork} hands back a result, and a scan that
     * was still running would be cut off between reading a message and
     * storing it.
     */
    @NonNull
    @Override
    public Result doWork() {
        ExpenseRepository repository = new ExpenseRepository(getApplicationContext());
        try {
            ScanResult result = repository.scanBlocking();
            Log.i(TAG, "periodic scan: " + result);
            return Result.success();
        } catch (RuntimeException e) {
            // A missing READ_SMS is not an error and never reaches here:
            // SmsScanner catches the SecurityException and reports nothing
            // scanned, so an ungranted permission is a quiet no-op rather
            // than a job that retries forever.
            Log.w(TAG, "periodic scan failed", e);
            return Result.retry();
        } finally {
            repository.shutdown();
        }
    }
}
