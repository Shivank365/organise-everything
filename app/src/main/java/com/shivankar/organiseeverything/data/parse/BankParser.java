package com.shivankar.organiseeverything.data.parse;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Optional;

/**
 * One message family. Axis sends account and card alerts from the same entity
 * code, so a parser has to recognise its own family from the body rather than
 * trusting the sender to have narrowed it down.
 */
public interface BankParser {

    /** Stable identifier, stored on the expense. */
    @NonNull
    String family();

    /**
     * @return the transaction, or empty when this message is not this
     *         parser's family. Empty is normal and is not an error.
     */
    @NonNull
    Optional<ParsedTransaction> parse(@Nullable String body);
}
