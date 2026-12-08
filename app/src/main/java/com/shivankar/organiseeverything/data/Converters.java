package com.shivankar.organiseeverything.data;

import androidx.annotation.Nullable;
import androidx.room.TypeConverter;

import com.shivankar.organiseeverything.data.parse.Direction;

public final class Converters {

    @TypeConverter
    @Nullable
    public static String fromDirection(@Nullable Direction direction) {
        return direction == null ? null : direction.name();
    }

    @TypeConverter
    @Nullable
    public static Direction toDirection(@Nullable String name) {
        return name == null ? null : Direction.valueOf(name);
    }

    @TypeConverter
    @Nullable
    public static String fromTxnKind(@Nullable TxnKind kind) {
        return kind == null ? null : kind.name();
    }

    @TypeConverter
    @Nullable
    public static TxnKind toTxnKind(@Nullable String name) {
        return name == null ? null : TxnKind.valueOf(name);
    }
}
