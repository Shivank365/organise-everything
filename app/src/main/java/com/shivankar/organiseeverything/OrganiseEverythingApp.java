package com.shivankar.organiseeverything;

import android.app.Application;
import android.util.Log;

import com.shivankar.organiseeverything.work.ScanScheduler;

/**
 * Exists to register the periodic scan once per process.
 *
 * <p>Scheduling from an activity would tie it to a screen being opened, which
 * is the problem the periodic scan is there to solve. WorkManager persists the
 * registration itself and restores it after a reboot, so this runs on every
 * start only to be sure it survives an app update.
 */
public class OrganiseEverythingApp extends Application {

    private static final String TAG = "OrganiseEverythingApp";

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            ScanScheduler.ensureScheduled(this);
        } catch (RuntimeException e) {
            // Deliberately swallowed. An exception thrown out of onCreate
            // stops the whole app from starting, and failing to register a
            // background job is nowhere near bad enough to deserve that: the
            // scan on the expenses tab still runs, so what is lost is
            // promptness, not data. ScanScheduler itself stays strict, so its
            // own tests still see a real failure when there is one.
            Log.w(TAG, "could not schedule the periodic scan", e);
        }
    }
}
