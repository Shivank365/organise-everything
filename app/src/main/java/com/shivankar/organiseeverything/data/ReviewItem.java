package com.shivankar.organiseeverything.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

/**
 * A message that was neither counted nor thrown away.
 *
 * <p>The body is kept here deliberately: this is the bucket a person looks at.
 * Messages that must never reach disk are discarded by the filter and never
 * become a row.
 */
@Entity(tableName = "review_items",
        indices = {@Index(value = "dedupeKey", unique = true)})
public class ReviewItem {

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String dedupeKey = "";

    @NonNull
    public String rawSender = "";

    @Nullable
    public String entityCode;

    @NonNull
    public String body = "";

    public long receivedAt;

    /** Why the filter or the parser registry sent it here. */
    @NonNull
    public String reason = "";

    public boolean resolved;
}
