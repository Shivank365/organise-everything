package com.shivankar.organiseeverything.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * One on-device setting, by key.
 *
 * <p>Holds what the app must know about its user and cannot carry in source:
 * at present the account holder's own name, which the counterparty strategy
 * matches a self-transfer against. Like {@link MyAccount}, it starts empty.
 */
@Entity(tableName = "app_settings")
public class AppSetting {

    @PrimaryKey
    @NonNull
    public String key = "";

    @NonNull
    public String value = "";

    public AppSetting() {
    }

    @NonNull
    public static AppSetting of(@NonNull String key, @NonNull String value) {
        AppSetting setting = new AppSetting();
        setting.key = key;
        setting.value = value;
        return setting;
    }
}
