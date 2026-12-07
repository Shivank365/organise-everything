package com.shivankar.organiseeverything.data;

import androidx.annotation.NonNull;
import androidx.annotation.VisibleForTesting;

import com.shivankar.organiseeverything.data.sms.SenderLookup;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The editable list of senders this app trusts.
 *
 * <p>Seeded once with the four banks in use and then owned by the user: the
 * debug screen can add a code the moment an unknown sender shows up in the
 * review bucket, which is the whole point of keeping this in a table.
 */
public class SenderRegistry {

    private final KnownSenderDao dao;

    public SenderRegistry(@NonNull KnownSenderDao dao) {
        this.dao = dao;
    }

    /** The banks this app was built for. Inserted only into an empty table. */
    @NonNull
    @VisibleForTesting
    public static List<KnownSender> defaults(long now) {
        return new ArrayList<>(Arrays.asList(
                KnownSender.of("AXISBK", "Axis Bank", "AXIS", true, now),
                KnownSender.of("CANBNK", "Canara Bank", "CANARA", true, now),
                KnownSender.of("HDFCBK", "HDFC Bank", "HDFC", true, now),
                KnownSender.of("HSBCIN", "HSBC", "HSBC", true, now)));
    }

    /**
     * Inserts the defaults if the table has never been populated. Existing
     * rows are left alone, so a sender the user removed stays removed.
     */
    public void ensureSeeded(long now) {
        if (dao.count() == 0) {
            dao.insertAllIgnoringExisting(defaults(now));
        }
    }

    /** A snapshot of the codes worth trusting, for the filter to match against. */
    @NonNull
    public SenderLookup snapshot() {
        return SenderLookup.of(dao.transactionalCodes());
    }

    /** Called from the debug screen when an unknown sender turns out to be real. */
    public void add(@NonNull String entityCode, @NonNull String bankName,
                    @NonNull String family, long now) {
        dao.upsert(KnownSender.of(
                entityCode.trim().toUpperCase(Locale.ROOT), bankName, family, true, now));
    }

    public void remove(@NonNull String entityCode) {
        dao.deleteByCode(entityCode.trim().toUpperCase(Locale.ROOT));
    }

    @NonNull
    public List<KnownSender> all() {
        return dao.getAllOnce();
    }
}
