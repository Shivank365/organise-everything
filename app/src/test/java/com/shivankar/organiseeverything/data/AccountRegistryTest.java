package com.shivankar.organiseeverything.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.room.Room;
import androidx.test.core.app.ApplicationProvider;

import com.shivankar.organiseeverything.data.transfer.TransferRules;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * The registry that holds the user's own accounts.
 *
 * <p>The first test is the important one: this table has no defaults, because
 * seeding it would mean committing real account digits to a public repository.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AccountRegistryTest {

    private static final long NOW = 1_800_000_000_000L;

    private AppDatabase db;
    private AccountRegistry registry;

    @Before
    public void openDatabase() {
        db = Room.inMemoryDatabaseBuilder(
                        ApplicationProvider.getApplicationContext(), AppDatabase.class)
                .allowMainThreadQueries()
                .build();
        registry = new AccountRegistry(db.myAccountDao(), db.appSettingDao());
    }

    @After
    public void closeDatabase() {
        db.close();
    }

    @Test
    public void aFreshInstallHasNoAccounts_andSaysSo() {
        assertFalse("nothing may be seeded from source", registry.isConfigured());
        assertTrue(registry.all().isEmpty());
        assertNull(registry.selfName());
        assertFalse("and the snapshot must admit it cannot match",
                registry.snapshot().canMatch());
    }

    @Test
    public void addingAnAccount_keepsOnlyItsDigits() {
        registry.addAccount("A/c no. XX4903", "Example savings", NOW);

        assertEquals(1, registry.all().size());
        assertEquals("4903", registry.all().get(0).maskDigits);
        assertFalse(registry.all().get(0).card);
        assertTrue(registry.snapshot().isMyAccount("XX4903"));
    }

    @Test
    public void addingACard_marksItAsOne() {
        registry.addCard("x9034", "Example card", NOW);

        assertTrue(registry.all().get(0).card);
        assertTrue(registry.snapshot().isMyCard("x9034"));
        assertFalse(registry.snapshot().isMyAccount("x9034"));
    }

    @Test
    public void aMaskWithTooFewDigits_isRefused() {
        registry.addAccount("X7", "Too short", NOW);

        assertTrue("a two-digit suffix would match half the inbox", registry.all().isEmpty());
    }

    @Test
    public void addingTheSameMaskTwice_replacesRatherThanDuplicates() {
        registry.addAccount("XX4903", "First label", NOW);
        registry.addAccount("XX4903", "Second label", NOW + 1);

        assertEquals(1, registry.all().size());
        assertEquals("Second label", registry.all().get(0).label);
    }

    @Test
    public void removingAnAccount_takesItOutOfTheSnapshot() {
        registry.addAccount("XX4903", "Example savings", NOW);
        registry.remove("XX4903");

        assertTrue(registry.all().isEmpty());
        assertFalse(registry.snapshot().isMyAccount("XX4903"));
    }

    @Test
    public void removingByADifferentlyWrittenMask_stillWorks() {
        registry.addAccount("XX4903", "Example savings", NOW);
        registry.remove("A/c 4903");

        assertTrue(registry.all().isEmpty());
    }

    @Test
    public void selfName_roundTripsAndCanBeCleared() {
        registry.setSelfName("  Priya Ramanathan  ");
        assertEquals("Priya Ramanathan", registry.selfName());
        assertTrue(registry.snapshot().namesSelf("PRIYA RAMANATH"));

        registry.setSelfName("");
        assertNull("an empty name must clear the setting, not store a blank", registry.selfName());
    }

    @Test
    public void aSelfNameAloneMakesTheRegistryConfigured() {
        registry.setSelfName("Priya Ramanathan");

        assertTrue(registry.isConfigured());
        assertTrue(registry.snapshot().canMatch());
    }

    @Test
    public void describe_saysPlainlyWhenNothingIsRegistered() {
        assertTrue(registry.describe().contains("none registered"));
        assertTrue(registry.describe().contains("(unset)"));
    }

    @Test
    public void describe_listsAccountsAndCardsSeparately() {
        registry.addAccount("XX4903", "Example savings", NOW);
        registry.addCard("XX7310", "Example card", NOW);
        registry.setSelfName("Priya Ramanathan");

        String described = registry.describe();
        assertTrue(described.contains("account 4903"));
        assertTrue(described.contains("card 7310"));
        assertTrue(described.contains("PRIYA RAMANATHAN"));
    }

    @Test
    public void snapshotIsTakenFresh_soAnAccountAddedNowIsInForce() {
        TransferRules before = registry.snapshot();
        registry.addAccount("XX4903", "Example savings", NOW);
        TransferRules after = registry.snapshot();

        assertFalse(before.isMyAccount("XX4903"));
        assertTrue(after.isMyAccount("XX4903"));
    }
}
