package com.shivankar.organiseeverything.data;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.room.TypeConverters;

/**
 * The single on-device database. Nothing in here ever leaves the phone: the
 * app declares no INTERNET permission and backup is disabled.
 *
 * <p>Destructive migration is deliberate while the schema is still moving —
 * see the plan. Revisit before the schema is worth preserving.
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
        version = 6,
        exportSchema = false)
@TypeConverters(Converters.class)
public abstract class AppDatabase extends RoomDatabase {

    private static final String NAME = "organise-everything.db";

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
                            .fallbackToDestructiveMigration()
                            .build();
                }
            }
        }
        return instance;
    }
}
