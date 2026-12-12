package com.shivankar.organiseeverything.work;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.work.ListenableWorker;
import androidx.work.testing.TestWorkerBuilder;

import com.shivankar.organiseeverything.data.AppDatabase;
import com.shivankar.organiseeverything.data.ScanState;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ScanWorkerTest {

    private final Context context = ApplicationProvider.getApplicationContext();
    private final ExecutorService background = Executors.newSingleThreadExecutor();

    /**
     * WorkManager never calls {@code doWork} on the main thread, and Room
     * refuses database access there. Calling it directly from the test thread
     * — which Robolectric treats as main — made the worker throw and return
     * {@code Retry}, which says nothing about the worker and everything about
     * the test. Everything here runs where production runs it.
     */
    private <T> T offMainThread(Callable<T> work) {
        try {
            return background.submit(work).get();
        } catch (InterruptedException | ExecutionException e) {
            throw new AssertionError(e);
        }
    }

    private ListenableWorker.Result runWorker() {
        return offMainThread(() -> TestWorkerBuilder.from(
                context, ScanWorker.class, background).build().doWork());
    }

    private ScanState scanState() {
        return offMainThread(() -> AppDatabase.get(context).scanStateDao().get());
    }

    @After
    public void tearDown() {
        offMainThread(() -> {
            AppDatabase.get(context).scanStateDao().clear();
            return null;
        });
        background.shutdown();
    }

    /**
     * There is no SMS provider under Robolectric, so the query returns a null
     * cursor. That is the same shape as an empty inbox and must not be an
     * error — a worker that failed here would back off and retry on a phone
     * that simply had no new messages.
     */
    @Test
    public void anEmptyInboxIsSuccessNotFailure() {
        assertEquals(ListenableWorker.Result.success(), runWorker());
    }

    /**
     * The first run must only plant the watermark. If the periodic scan ever
     * backfilled, installing the app would sweep up years of history, which
     * is precisely what the design refuses to do.
     */
    @Test
    public void theFirstRunSetsTheWatermarkAndReadsNothing() {
        assertEquals(ListenableWorker.Result.success(), runWorker());

        ScanState state = scanState();
        assertNotNull("the first scan should have planted a watermark", state);
        assertEquals("tracking starts at the first scan, not at the epoch",
                state.trackingSince, state.lastScannedAt);
    }

    /** Running again must be harmless: the scan is idempotent by design. */
    @Test
    public void runningTwiceDoesNotRestartTracking() {
        assertEquals(ListenableWorker.Result.success(), runWorker());
        ScanState first = scanState();
        assertNotNull(first);

        assertEquals(ListenableWorker.Result.success(), runWorker());
        ScanState second = scanState();
        assertNotNull(second);

        assertEquals("tracking must never restart, or the lookback becomes a backfill",
                first.trackingSince, second.trackingSince);
    }
}
