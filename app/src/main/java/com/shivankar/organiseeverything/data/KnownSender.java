package com.shivankar.organiseeverything.data;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * One bank's DLT entity code, and what to do with messages carrying it.
 *
 * <p>Held in a table rather than in code so that accepting a newly observed
 * sender is a tap on the debug screen instead of a rebuild and reinstall.
 */
@Entity(tableName = "known_senders")
public class KnownSender {

    /** Six-character DLT entity code, upper case. AXISBK, CANBNK and so on. */
    @PrimaryKey
    @NonNull
    public String entityCode = "";

    /** Shown to a human; never matched on. */
    @NonNull
    public String bankName = "";

    /** Which parser family handles this sender, once those exist. */
    @NonNull
    public String family = "";

    /**
     * Header text that also identifies this bank, comma separated, upper case.
     *
     * <p>Not every bank sends over DLT. Canara's alerts arrive from a header
     * reading "Canara Bank": no route, no suffix, no six-character entity
     * code to find. Matching on the entity code alone would drop every Canara
     * transaction on the floor, so a sender may carry alias text that is
     * matched against the raw header when the structured patterns fail.
     */
    @NonNull
    public String aliases = "";

    /** False parks a sender in the registry without trusting its messages. */
    public boolean transactional = true;

    public long addedAt;

    public KnownSender() {
    }

    @NonNull
    public static KnownSender of(@NonNull String entityCode,
                                 @NonNull String bankName,
                                 @NonNull String family,
                                 boolean transactional,
                                 long addedAt) {
        return of(entityCode, bankName, family, "", transactional, addedAt);
    }

    @NonNull
    public static KnownSender of(@NonNull String entityCode,
                                 @NonNull String bankName,
                                 @NonNull String family,
                                 @NonNull String aliases,
                                 boolean transactional,
                                 long addedAt) {
        KnownSender sender = new KnownSender();
        sender.entityCode = entityCode;
        sender.bankName = bankName;
        sender.family = family;
        sender.aliases = aliases;
        sender.transactional = transactional;
        sender.addedAt = addedAt;
        return sender;
    }
}
