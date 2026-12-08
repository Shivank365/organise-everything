package com.shivankar.organiseeverything.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * One account or card the user owns, by the digits the bank reveals.
 *
 * <p><strong>This table ships empty, and that is the point.</strong> Deciding
 * that a transfer is internal means knowing which accounts are mine, and that
 * knowledge is the user's real account digits. Seeding them in source would
 * publish them: this repository is public. So the defaults are nothing at all,
 * the user adds their own from the debug screen on the device, and the digits
 * live only in the on-device database.
 *
 * <p>The consequence is honest and worth stating: on a fresh install no
 * transfer can be detected, because the app does not yet know whose money it
 * is looking at. {@link com.shivankar.organiseeverything.data.transfer.TransferRules}
 * reports that state rather than guessing.
 */
@Entity(tableName = "my_accounts")
public class MyAccount {

    /**
     * The revealed digits only, no mask characters: XX4903 is stored as 4903,
     * Canara's XXX318 as 318.
     *
     * <p>Banks disagree about how many digits they show — Canara reveals
     * three where Axis reveals four — so matching is on a digit suffix and
     * never on the mask as written.
     */
    @PrimaryKey
    @NonNull
    public String maskDigits = "";

    /** Shown to a human on the debug screen. Never matched on. */
    @NonNull
    public String label = "";

    /** True for a credit card, false for a bank account. Bill payments need the difference. */
    public boolean card;

    public long addedAt;

    public MyAccount() {
    }

    @NonNull
    public static MyAccount of(@NonNull String mask,
                               @NonNull String label,
                               boolean card,
                               long addedAt) {
        MyAccount account = new MyAccount();
        account.maskDigits = digitsOf(mask);
        account.label = label;
        account.card = card;
        account.addedAt = addedAt;
        return account;
    }

    /**
     * Strips everything that is not a digit, so a mask can be entered in
     * whatever form the bank wrote it: XX4903, x9034, Acct XXX318, 4417.
     */
    @NonNull
    public static String digitsOf(@Nullable String mask) {
        if (mask == null) {
            return "";
        }
        return mask.replaceAll("\\D", "");
    }
}
