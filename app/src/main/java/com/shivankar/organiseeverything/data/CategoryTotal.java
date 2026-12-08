package com.shivankar.organiseeverything.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/** One category's share of a month's spending. */
public final class CategoryTotal {

    /** Null for rows the user has not categorised yet. */
    @Nullable
    public final String category;

    public final long totalPaise;

    public final int count;

    public CategoryTotal(@Nullable String category, long totalPaise, int count) {
        this.category = category;
        this.totalPaise = totalPaise;
        this.count = count;
    }

    public boolean isUncategorised() {
        return category == null || category.trim().isEmpty();
    }

    @NonNull
    @Override
    public String toString() {
        return (isUncategorised() ? "(uncategorised)" : category)
                + " " + totalPaise + " over " + count;
    }
}
