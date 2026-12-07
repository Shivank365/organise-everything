package com.shivankar.organiseeverything.data.sms;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * A sender header broken into the part that changes and the part that does not.
 *
 * <p>An Indian DLT header reads {@code JD-AXISBK-S}: a two-letter telecom
 * route, a six-character entity code, and a category suffix. The route depends
 * on which operator and template carried the message and changes without
 * notice. The entity code identifies the bank and does not.
 */
public final class NormalisedSender {

    /** Exactly as the inbox reported it. */
    @NonNull
    public final String raw;

    /** Two-letter telecom route, or null when the header carried none. */
    @Nullable
    public final String route;

    /** Six-character entity code, upper case, or null when none was found. */
    @Nullable
    public final String entityCode;

    /** Single-letter category suffix, upper case, or null when absent. */
    @Nullable
    public final String categorySuffix;

    NormalisedSender(@NonNull String raw,
                     @Nullable String route,
                     @Nullable String entityCode,
                     @Nullable String categorySuffix) {
        this.raw = raw;
        this.route = route;
        this.entityCode = entityCode;
        this.categorySuffix = categorySuffix;
    }

    public boolean hasEntityCode() {
        return entityCode != null;
    }

    /**
     * A {@code -P} suffix marks the message promotional. This is decided on
     * the suffix alone: guessing from keywords in the body gets it wrong in
     * both directions.
     */
    public boolean isPromotional() {
        return "P".equals(categorySuffix);
    }

    @NonNull
    @Override
    public String toString() {
        return "NormalisedSender{raw=" + raw
                + ", route=" + route
                + ", entity=" + entityCode
                + ", suffix=" + categorySuffix + '}';
    }
}
