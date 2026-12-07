package com.shivankar.organiseeverything.data.parse;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDateTime;

/** What a parser managed to pull out of one message. */
public final class ParsedTransaction {

    /** Which parser produced this, for debugging and for routing later. */
    @NonNull
    public final String family;

    public final long amountPaise;

    @NonNull
    public final Direction direction;

    /** The masked account or card, as the bank wrote it: XX4903, x9034, 4417. */
    @Nullable
    public final String accountMask;

    /** Whoever the money went to or came from, where the message names them. */
    @Nullable
    public final String counterparty;

    /**
     * UPI reference. The one identifier stable enough to key on: both legs of
     * an internal transfer carry the same one.
     */
    @Nullable
    public final String reference;

    /**
     * The timestamp written in the body. Stored for reference only — nothing
     * buckets on it, because the SMS timestamp is the expense date.
     */
    @Nullable
    public final LocalDateTime bodyTimestamp;

    public ParsedTransaction(@NonNull String family,
                             long amountPaise,
                             @NonNull Direction direction,
                             @Nullable String accountMask,
                             @Nullable String counterparty,
                             @Nullable String reference,
                             @Nullable LocalDateTime bodyTimestamp) {
        this.family = family;
        this.amountPaise = amountPaise;
        this.direction = direction;
        this.accountMask = accountMask;
        this.counterparty = counterparty;
        this.reference = reference;
        this.bodyTimestamp = bodyTimestamp;
    }

    @NonNull
    @Override
    public String toString() {
        return family + " " + direction + " " + MoneyParser.format(amountPaise)
                + " acct=" + accountMask + " to=" + counterparty + " ref=" + reference;
    }
}
