package com.shivankar.organiseeverything;

import static org.junit.Assert.assertNotNull;

import android.app.Application;

import androidx.test.core.app.ApplicationProvider;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * The app must start even when the periodic scan cannot be registered.
 *
 * <p>This is not a hypothetical. Scheduling from {@code onCreate} without
 * catching took down every Robolectric test in the suite the first time it
 * was written, because WorkManager is not initialised there — and an
 * exception out of {@code onCreate} means the app does not launch at all.
 * Under Robolectric that failure is the default, so simply getting an
 * application instance here exercises the recovery path.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class OrganiseEverythingAppTest {

    @Test
    public void startsEvenWhenTheScanCannotBeScheduled() {
        Application app = ApplicationProvider.getApplicationContext();
        assertNotNull(app);
    }
}
