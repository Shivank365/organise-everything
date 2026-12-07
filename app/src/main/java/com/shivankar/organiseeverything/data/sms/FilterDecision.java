package com.shivankar.organiseeverything.data.sms;

import androidx.annotation.NonNull;

/** What the filter decided, and the rule that decided it. */
public final class FilterDecision {

    @NonNull
    public final FilterOutcome outcome;

    /** Short, human-readable, shown in the review list and the debug screen. */
    @NonNull
    public final String reason;

    @NonNull
    public final NormalisedSender sender;

    FilterDecision(@NonNull FilterOutcome outcome,
                   @NonNull String reason,
                   @NonNull NormalisedSender sender) {
        this.outcome = outcome;
        this.reason = reason;
        this.sender = sender;
    }

    public boolean isDiscard() {
        return outcome == FilterOutcome.DISCARD;
    }

    public boolean isReview() {
        return outcome == FilterOutcome.REVIEW;
    }

    public boolean isAccept() {
        return outcome == FilterOutcome.ACCEPT;
    }

    @NonNull
    @Override
    public String toString() {
        return outcome + " (" + reason + ")";
    }
}
