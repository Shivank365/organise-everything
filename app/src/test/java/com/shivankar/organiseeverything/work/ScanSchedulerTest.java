package com.shivankar.organiseeverything.work;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.core.app.ApplicationProvider;
import androidx.work.Configuration;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;
import androidx.work.testing.SynchronousExecutor;
import androidx.work.testing.WorkManagerTestInitHelper;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class ScanSchedulerTest {

    private Context context;

    @Before
    public void setUp() {
        context = ApplicationProvider.getApplicationContext();
        Configuration config = new Configuration.Builder()
                .setExecutor(new SynchronousExecutor())
                .build();
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config);
    }

    private List<WorkInfo> scheduled() throws ExecutionException, InterruptedException {
        return WorkManager.getInstance(context)
                .getWorkInfosForUniqueWork(ScanScheduler.UNIQUE_WORK_NAME)
                .get();
    }

    @Test
    public void schedulesTheScanUnderItsUniqueName() throws Exception {
        assertTrue("nothing should be scheduled before the call", scheduled().isEmpty());

        ScanScheduler.ensureScheduled(context);

        List<WorkInfo> work = scheduled();
        assertEquals(1, work.size());
        assertFalse("the scan should not already have been cancelled",
                work.get(0).getState().isFinished());
    }

    /**
     * What this proves is that repeated process starts do not pile up work and
     * do not disturb the registration already in place.
     *
     * <p>What it cannot prove is {@code KEEP} over {@code UPDATE}: the two were
     * measured to be indistinguishable for an unchanged request — same work id,
     * same next scheduled time — so a mutation from one to the other passes
     * here. That gap is real and is named rather than hidden; see the reasoning
     * on {@link ScanScheduler#ensureScheduled}. The policy this would catch is
     * the old {@code REPLACE}, which cancelled and recreated the work.
     */
    @Test
    public void repeatedCallsLeaveTheSameSingleScheduledScan() throws Exception {
        ScanScheduler.ensureScheduled(context);
        UUID firstId = scheduled().get(0).getId();

        ScanScheduler.ensureScheduled(context);
        ScanScheduler.ensureScheduled(context);

        List<WorkInfo> work = scheduled();
        assertEquals("repeated process starts must not pile up work", 1, work.size());
        assertEquals("the existing registration should have been left in place",
                firstId, work.get(0).getId());
    }

    /**
     * The interval is the whole point of the class, so it is worth asserting
     * rather than trusting. Six hours, expressed in the units WorkManager
     * actually stores.
     */
    @Test
    public void runsEverySixHours() {
        assertEquals(TimeUnit.HOURS.toMillis(6),
                TimeUnit.HOURS.toMillis(ScanScheduler.INTERVAL_HOURS));
        assertTrue("WorkManager refuses a period under 15 minutes",
                TimeUnit.HOURS.toMillis(ScanScheduler.INTERVAL_HOURS)
                        >= PeriodicMinimum.MILLIS);
    }

    /** WorkManager's documented floor for periodic work. */
    private static final class PeriodicMinimum {
        static final long MILLIS = TimeUnit.MINUTES.toMillis(15);
    }
}
