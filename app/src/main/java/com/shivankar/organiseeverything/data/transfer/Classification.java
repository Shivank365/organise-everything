package com.shivankar.organiseeverything.data.transfer;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.shivankar.organiseeverything.data.TxnKind;

/** What the classifier decided, and the reason, which is stored with the row. */
public final class Classification {

    @NonNull
    public final TxnKind kind;

    /** Plain words, kept so a wrong match can be understood rather than guessed at. */
    @NonNull
    public final String reason;

    /** The row holding the other leg, when one was found. */
    @Nullable
    public final Long matchedExpenseId;

    private Classification(@NonNull TxnKind kind,
                           @NonNull String reason,
                           @Nullable Long matchedExpenseId) {
        this.kind = kind;
        this.reason = reason;
        this.matchedExpenseId = matchedExpenseId;
    }

    @NonNull
    public static Classification expense(@NonNull String reason) {
        return new Classification(TxnKind.EXPENSE, reason, null);
    }

    @NonNull
    public static Classification transfer(@NonNull String reason, @Nullable Long matchedId) {
        return new Classification(TxnKind.TRANSFER, reason, matchedId);
    }

    @NonNull
    public static Classification billPayment(@NonNull String reason) {
        return new Classification(TxnKind.BILL_PAYMENT, reason, null);
    }

    public boolean countsAsSpending() {
        return kind == TxnKind.EXPENSE;
    }

    @NonNull
    @Override
    public String toString() {
        return kind + " (" + reason + ")"
                + (matchedExpenseId == null ? "" : " matched=" + matchedExpenseId);
    }
}
