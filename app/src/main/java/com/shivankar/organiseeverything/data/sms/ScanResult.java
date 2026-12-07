package com.shivankar.organiseeverything.data.sms;

import androidx.annotation.NonNull;

/** What one scan did. Counters only; discarded messages leave no other trace. */
public final class ScanResult {

    public int scanned;
    public int discarded;
    public int reviewed;
    public int stored;
    public int duplicates;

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
                + ", review " + reviewed
                + ", duplicate " + duplicates
                + ", discarded " + discarded;
    }
}
