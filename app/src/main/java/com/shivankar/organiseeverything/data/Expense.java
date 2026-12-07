package com.shivankar.organiseeverything.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import com.shivankar.organiseeverything.data.parse.Direction;

/** One parsed transaction, stored. Amounts are paise, never a decimal type. */
@Entity(tableName = "expenses",
        indices = {@Index(value = "dedupeKey", unique = true)})
public class Expense {

    @PrimaryKey(autoGenerate = true)
    public long id;

    /** Unique. See {@link com.shivankar.organiseeverything.data.sms.MessageKey}. */
    @NonNull
    public String dedupeKey = "";

    public long amountPaise;

    @NonNull
    public Direction direction = Direction.DEBIT;

    @Nullable
    public String accountMask;

    @Nullable
    public String counterparty;

    @Nullable
    public String reference;

    /** The SMS timestamp. This is the expense date, and the only one binned on. */
    public long occurredAt;

    /** The timestamp written in the body, kept for reference only. */
    @Nullable
    public Long bodyTimestamp;

    @NonNull
    public String entityCode = "";

    @NonNull
    public String family = "";

    /** Free text, assigned later. An enum would force a migration per category. */
    @Nullable
    public String category;
}
