package com.shivankar.organiseeverything.data;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;
import androidx.room.migration.Migration;

/**
 * The single on-device database. Nothing in here ever leaves the phone: the
 * app declares no INTERNET permission and backup is disabled.
 *
 * <h2>Migrations</h2>
 *
 * <p>There is no {@code fallbackToDestructiveMigration()} here, and adding one
 * back would be a mistake worth explaining. With it, bumping {@code version}
 * without writing a migration drops every table and rebuilds it empty — and
 * the app then opens looking entirely normal, because an empty expenses list
 * is a legitimate state. No crash, no log line, nothing to notice. Since
 * {@code SmsScanner} never reads below its watermark, the rows cannot be
 * recovered by rescanning afterwards.
 *
 * <p>Without it, the same mistake throws {@code IllegalStateException} the
 * first time the database is opened. That is the entire trade: a loud failure
 * on a debug build instead of a silent one on the phone.
 *
 * <p>So every version bump needs an entry in {@link #MIGRATIONS} and a test in
 * {@code AppDatabaseMigrationTest}. The exported schemas under
 * {@code app/schemas} are what make that test possible.
 */
@Database(
        entities = {
                TodoItem.class,
                KnownSender.class,
                Expense.class,
                ReviewItem.class,
                ScanState.class,
                MyAccount.class,
                AppSetting.class
        },
        version = AppDatabase.VERSION,
        exportSchema = true)
@TypeConverters(Converters.class)
public abstract class AppDatabase extends RoomDatabase {

    /**
     * The schema version, as a constant because {@code @Database} is compiled
     * with {@code RetentionPolicy.CLASS} and so cannot be read by reflection
     * at runtime. The migration tests need this number to know which exported
     * schema to demand and which gaps must be bridged.
     *
     * <p>Bumping it means adding a {@link Migration} to {@link #MIGRATIONS}
     * and committing the newly exported {@code app/schemas} JSON.
     */
    @VisibleForTesting
    static final int VERSION = 6;

    private static final String NAME = "organise-everything.db";

    /**
     * Every migration ever written, in order. Empty is correct today: the
     * schema has only ever reached version 6, and it got there by
     * uninstall-and-reinstall during development, so no device holds an
     * earlier shape worth preserving.
     *
     * <p>The next schema change adds a {@code Migration(6, 7)} here. Most of
     * what is planned needs new tables rather than altered ones, which is the
     * easy case — existing rows are untouched. Altering or dropping a column
     * is where data actually goes missing, and where the migration test earns
     * its keep.
     */
    @VisibleForTesting
    static final Migration[] MIGRATIONS = new Migration[0];

    public abstract TodoDao todoDao();

    public abstract KnownSenderDao knownSenderDao();

    public abstract ExpenseDao expenseDao();

    public abstract ReviewItemDao reviewItemDao();

    public abstract ScanStateDao scanStateDao();

    public abstract MyAccountDao myAccountDao();

    public abstract AppSettingDao appSettingDao();

    private static volatile AppDatabase instance;

    public static AppDatabase get(@NonNull Context context) {
        if (instance == null) {
            synchronized (AppDatabase.class) {
                if (instance == null) {
                    instance = Room.databaseBuilder(
                                    context.getApplicationContext(), AppDatabase.class, NAME)
                            .addMigrations(MIGRATIONS)
                            .build();
                }
            }
        }
        return instance;
    }
}
