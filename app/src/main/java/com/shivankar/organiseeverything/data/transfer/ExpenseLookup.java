package com.shivankar.organiseeverything.data.transfer;

import androidx.annotation.NonNull;

import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.parse.Direction;

import java.util.List;

/**
 * The stored rows the classifier is allowed to look at.
 *
 * <p>An interface rather than the DAO, so the whole of transfer detection runs
 * as plain Java in a unit test with no database and no device.
 */
public interface ExpenseLookup {

    /** Rows carrying this UPI reference, either direction. */
    @NonNull
    List<Expense> byReference(@NonNull String reference);

    /** Rows of this amount and direction whose SMS timestamp falls in the window. */
    @NonNull
    List<Expense> inWindow(long amountPaise,
                           @NonNull Direction direction,
                           long fromMillis,
                           long toMillis);
}
