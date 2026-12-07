package com.shivankar.organiseeverything.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.shivankar.organiseeverything.data.sms.SenderLookup;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class SenderRegistryTest {

    private static final long NOW = 1_700_000_000_000L;

    private AppDatabase db;
    private KnownSenderDao dao;
    private SenderRegistry registry;

    @Before
    public void openDatabase() {
        db = Room.inMemoryDatabaseBuilder(
                        ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        dao = db.knownSenderDao();
        registry = new SenderRegistry(dao);
    }

    @After
    public void closeDatabase() {
        db.close();
    }

    @Test
    public void seedsTheFourBanksIntoAnEmptyTable() {
        registry.ensureSeeded(NOW);

        assertEquals(4, dao.count());
        SenderLookup lookup = registry.snapshot();
        assertTrue(lookup.isKnown("AXISBK"));
        assertTrue(lookup.isKnown("CANBNK"));
        assertTrue(lookup.isKnown("HDFCBK"));
        assertTrue(lookup.isKnown("HSBCIN"));
    }

    @Test
    public void seedingTwiceDoesNotDuplicate() {
        registry.ensureSeeded(NOW);
        registry.ensureSeeded(NOW + 1000);

        assertEquals(4, dao.count());
    }

    @Test
    public void addMakesANewCodeKnownWithoutARebuild() {
        registry.ensureSeeded(NOW);
        assertFalse(registry.snapshot().isKnown("NEWBNK"));

        registry.add("newbnk", "New Bank", "UNKNOWN", NOW);

        assertTrue("a tap on the debug screen, not a reinstall",
                registry.snapshot().isKnown("NEWBNK"));
        assertEquals("NEWBNK", dao.findByCode("NEWBNK").entityCode);
    }

    @Test
    public void removeMakesACodeUnknownAgain() {
        registry.ensureSeeded(NOW);

        registry.remove("HSBCIN");

        assertFalse(registry.snapshot().isKnown("HSBCIN"));
        assertEquals(3, dao.count());
    }

    @Test
    public void seedingDoesNotResurrectASenderTheUserRemoved() {
        registry.ensureSeeded(NOW);
        registry.remove("HSBCIN");

        registry.ensureSeeded(NOW + 1000);

        assertFalse("the table is not empty, so nothing is re-seeded",
                registry.snapshot().isKnown("HSBCIN"));
        assertEquals(3, dao.count());
    }

    @Test
    public void aSenderParkedAsNonTransactionalIsNotInTheSnapshot() {
        dao.upsert(KnownSender.of("PARKED", "Parked Bank", "NONE", false, NOW));

        assertEquals(1, dao.count());
        assertFalse("known about, but not trusted", registry.snapshot().isKnown("PARKED"));
    }

    @Test
    public void codesAreStoredUpperCaseWhateverTheCallerTypes() {
        registry.add("  axisbk  ", "Axis Bank", "AXIS", NOW);

        assertEquals("AXISBK", dao.getAllOnce().get(0).entityCode);
    }

    @Test
    public void theSnapshotCarriesTheAliasForTheBankWithNoDltHeader() {
        registry.ensureSeeded(NOW);

        SenderLookup lookup = registry.snapshot();

        assertEquals("CANBNK", lookup.matchTokens().get("CANARA BANK"));
        assertEquals("CANBNK", lookup.matchTokens().get("CANARABANK"));
        // Every code still maps to itself.
        assertEquals("AXISBK", lookup.matchTokens().get("AXISBK"));
    }

    @Test
    public void aSenderRemovedFromTheTableTakesItsAliasesWithIt() {
        registry.ensureSeeded(NOW);
        registry.remove("CANBNK");

        SenderLookup lookup = registry.snapshot();

        assertFalse(lookup.isKnown("CANBNK"));
        assertFalse(lookup.matchTokens().containsKey("CANARA BANK"));
    }
}
