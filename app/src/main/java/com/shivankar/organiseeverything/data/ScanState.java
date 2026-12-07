package com.shivankar.organiseeverything.data;

import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * The scan watermark: the timestamp of the newest message already considered.
 *
 * <p>One row, always. Correctness stops depending on when the background job
 * fires, which Samsung decides, because a scan covers everything since the
 * watermark however long ago that was.
 */
@Entity(tableName = "scan_state")
public class ScanState {

    public static final int SINGLETON_ID = 1;

    @PrimaryKey
    public int id = SINGLETON_ID;

    public long lastScannedAt;

    /**
     * When tracking started: the first run's timestamp, never moved again.
     *
     * <p>The lookback window is clamped to this, so no amount of re-reading can
     * ever reach a message that arrived before the app was installed.
     */
    public long trackingSince;
}
