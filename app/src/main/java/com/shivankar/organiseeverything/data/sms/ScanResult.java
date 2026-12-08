package com.shivankar.organiseeverything.data.sms;

import androidx.annotation.NonNull;

/** What one scan did. Counters only; discarded messages leave no other trace. */
public final class ScanResult {

    public int scanned;
    public int discarded;
    public int reviewed;
    public int stored;
    public int duplicates;

    /**
     * Rows stored but not counted as spending: both legs of an internal
     * transfer, and a card bill payment. Reported separately because "stored 5"
     * with two of them transfers is a different day from five real expenses.
     *
     * <p>Not named for transfers: a bill payment is counted here too, and a
     * status line reading "3 transfer" when one of the three settled a card
     * says something false.
     */
    public int excluded;

    /** True when this run only set the watermark, reading nothing. */
    public boolean initialisedWatermark;

    public long from;
    public long to;

    @NonNull
    @Override
    public String toString() {
        if (initialisedWatermark) {
            return "watermark set, no history read";
        }
        return "scanned " + scanned
                + ", stored " + stored
                + (excluded > 0 ? " (" + excluded + " excluded)" : "")
                + ", review " + reviewed
                + ", duplicate " + duplicates
                + ", discarded " + discarded;
    }
}
