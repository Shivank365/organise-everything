package com.shivankar.organiseeverything;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import com.google.android.material.bottomnavigation.BottomNavigationView;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

/**
 * Proves the Robolectric setup actually runs on the JVM. Without it the Room and
 * DAO tests that follow would be instrumented tests, which gradlew test skips,
 * leaving CI green over an untested data layer.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class MainActivityTest {

    @Test
    public void bottomBarCarriesTheThreeTabs() {
        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class);
        MainActivity activity = controller.setup().get();

        BottomNavigationView bottomNav = activity.findViewById(R.id.bottomNav);
        assertNotNull("bottom navigation view is missing", bottomNav);
        assertEquals("expected three tabs", 3, bottomNav.getMenu().size());
    }
}
