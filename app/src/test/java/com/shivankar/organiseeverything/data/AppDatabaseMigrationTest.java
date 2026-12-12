package com.shivankar.organiseeverything.data;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.database.Cursor;

import androidx.room.Room;
import androidx.room.migration.Migration;
import androidx.room.testing.MigrationTestHelper;
import androidx.sqlite.db.SupportSQLiteDatabase;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Rule;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/**
 * Guards the one failure in this app that destroys data silently.
 *
 * <p>With {@code fallbackToDestructiveMigration()}, bumping the schema version
 * without writing a migration drops every table and rebuilds it empty. The app
 * then opens looking perfectly normal — an empty expenses list is a legitimate
 * state, so there is nothing to notice. And because {@code SmsScanner} never
 * reads below its watermark, rescanning cannot bring the rows back.
 *
 * <p>These tests make that mistake impossible to commit by accident rather
 * than merely discouraged in a comment.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class AppDatabaseMigrationTest {

    private static final String TEST_DB = "migration-test.db";

    /** Matches the {@code room.schemaLocation} set in app/build.gradle.kts. */
    private static final String SCHEMA_DIR =
            "schemas/com.shivankar.organiseeverything.data.AppDatabase";

    @Rule
    public MigrationTestHelper helper = new MigrationTestHelper(
            InstrumentationRegistry.getInstrumentation(), AppDatabase.class);

    /**
     * Read from the constant, not from the annotation: {@code @Database} is
     * compiled with {@code RetentionPolicy.CLASS} and is simply not there at
     * runtime, so reflecting on it silently returns null.
     */
    private static int declaredVersion() {
        return AppDatabase.VERSION;
    }

    /**
     * Unit tests may run with the module directory or the repository root as
     * the working directory depending on how Gradle was invoked, so try both
     * rather than assuming.
     */
    private static File schemaDir() {
        File inModule = new File(SCHEMA_DIR);
        return inModule.isDirectory() ? inModule : new File("app", SCHEMA_DIR);
    }

    private static TreeSet<Integer> exportedVersions() {
        TreeSet<Integer> versions = new TreeSet<>();
        File[] files = schemaDir().listFiles((dir, name) -> name.endsWith(".json"));
        if (files != null) {
            for (File file : files) {
                versions.add(Integer.parseInt(
                        file.getName().substring(0, file.getName().length() - ".json".length())));
            }
        }
        return versions;
    }

    /**
     * The export is the foundation everything else rests on: without a JSON
     * for the current version there is nothing to diff the next one against,
     * and MigrationTestHelper cannot build the old database at all.
     *
     * <p>What this catches is {@code exportSchema} being switched off again,
     * or the directory being deleted — verified by mutation, both fail here.
     * What it cannot catch is a bumped version whose JSON was never committed,
     * because the build regenerates the file before the test runs. Git is what
     * catches that one; the gap is named here rather than papered over.
     */
    @Test
    public void currentVersionHasAnExportedSchema() {
        int version = declaredVersion();
        File schema = new File(schemaDir(), version + ".json");
        assertTrue("No exported schema for version " + version + " at " + schema.getAbsolutePath()
                        + ". Build the app after bumping the version and commit the JSON.",
                schema.isFile());
    }

    /**
     * The guard that arms itself. Today the oldest export is also the current
     * version, so no migration is required and this passes trivially. The
     * moment someone bumps to 7 and commits 7.json, it starts demanding a
     * Migration(6, 7) and fails until one exists.
     */
    @Test
    public void everyVersionGapIsBridgedByAMigration() {
        TreeSet<Integer> versions = exportedVersions();
        assertFalse("No exported schemas found at all", versions.isEmpty());

        List<String> missing = new ArrayList<>();
        for (int from = versions.first(); from < declaredVersion(); from++) {
            boolean bridged = false;
            for (Migration migration : AppDatabase.MIGRATIONS) {
                if (migration.startVersion <= from && migration.endVersion > from) {
                    bridged = true;
                    break;
                }
            }
            if (!bridged) {
                missing.add(from + " -> " + (from + 1));
            }
        }
        assertTrue("No migration covers: " + missing
                        + ". Add it to AppDatabase.MIGRATIONS and test it here.",
                missing.isEmpty());
    }

    /**
     * The behaviour itself: a database already on disk at the current version
     * keeps its rows when the app opens it through the production
     * configuration.
     */
    @Test
    public void anExistingDatabaseKeepsItsRows() throws IOException {
        int version = declaredVersion();

        SupportSQLiteDatabase old = helper.createDatabase(TEST_DB, version);
        old.execSQL("INSERT INTO expenses ("
                + "dedupeKey, amountPaise, direction, occurredAt,"
                + " entityCode, family, kind) VALUES ("
                + "'survives-the-upgrade', 123400, 'DEBIT', 1700000000000,"
                + " 'AXISBK', 'AXIS_ACCOUNT', 'EXPENSE')");
        old.close();

        Context context = ApplicationProvider.getApplicationContext();
        AppDatabase db = Room.databaseBuilder(context, AppDatabase.class, TEST_DB)
                .addMigrations(AppDatabase.MIGRATIONS)
                .allowMainThreadQueries()
                .build();
        try {
            List<Expense> rows = db.expenseDao().getAllOnce();
            assertEquals("The row written before the upgrade is gone."
                    + " Something is dropping tables.", 1, rows.size());
            assertEquals(123400L, rows.get(0).amountPaise);
            assertEquals("survives-the-upgrade", rows.get(0).dedupeKey);
        } finally {
            db.close();
        }
    }

    /**
     * Opening at the declared version must not silently rewrite the schema.
     * If Room's identity hash disagreed with the exported one this would fail,
     * which is the early warning that an entity changed without a version bump.
     */
    @Test
    public void schemaOnDiskMatchesWhatRoomExpects() throws IOException {
        int version = declaredVersion();
        helper.createDatabase(TEST_DB, version).close();

        SupportSQLiteDatabase db = helper.runMigrationsAndValidate(
                TEST_DB, version, true, AppDatabase.MIGRATIONS);
        try (Cursor cursor = db.query("SELECT name FROM sqlite_master"
                + " WHERE type='table' AND name='expenses'")) {
            assertTrue("expenses table missing after validation", cursor.moveToFirst());
        }
        db.close();
    }

    /**
     * A source-level assertion, which is unusual and deliberate.
     *
     * <p>There is no runtime way to observe that the builder does not call
     * {@code fallbackToDestructiveMigration()} — the call only has an effect
     * when a version gap exists, which is precisely the situation this test
     * suite exists to prevent reaching production. Reading the source is crude
     * but it actually stops the regression, and the cost of that regression is
     * every expense the phone has ever recorded.
     */
    @Test
    public void theDestructiveFallbackHasNotComeBack() throws IOException {
        File source = new File("src/main/java/com/shivankar/organiseeverything"
                + "/data/AppDatabase.java");
        if (!source.isFile()) {
            source = new File("app/src/main/java/com/shivankar/organiseeverything"
                    + "/data/AppDatabase.java");
        }
        assertTrue("Cannot find AppDatabase.java to inspect", source.isFile());

        String text = new String(Files.readAllBytes(source.toPath()), StandardCharsets.UTF_8);
        String call = "." + "fallbackToDestructiveMigration(";
        assertFalse("fallbackToDestructiveMigration() is back in AppDatabase."
                        + " It turns a missing migration into silent, permanent data loss."
                        + " Write the migration instead.",
                text.contains(call));
    }
}
