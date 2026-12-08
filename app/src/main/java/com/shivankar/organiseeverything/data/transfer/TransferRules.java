package com.shivankar.organiseeverything.data.transfer;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import com.shivankar.organiseeverything.data.MyAccount;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * What the app knows about whose money it is looking at: an immutable snapshot
 * taken once per scan.
 *
 * <p>Everything here is the user's own data, read from the device database and
 * never from source. An empty snapshot is the normal state of a fresh install;
 * {@link #canMatch()} says so plainly instead of letting the strategies run
 * blind and find nothing.
 */
public final class TransferRules {

    /**
     * Banks reveal different numbers of digits — Canara three, Axis four — so
     * a stored mask and a parsed one are compared by digit suffix. Three is
     * the floor: below it the suffix stops identifying an account at all.
     */
    @VisibleForTesting
    public static final int MIN_MASK_DIGITS = 3;

    /**
     * How much of a name must agree. A self-transfer credit names the payer
     * with the account holder's own name, truncated by the bank — Canara cuts
     * it at fourteen characters — so the comparison is a prefix one. Six
     * characters keeps a short shared prefix from marking a stranger's
     * payment as an internal transfer.
     */
    @VisibleForTesting
    public static final int MIN_NAME_PREFIX = 6;

    private final Set<String> accountDigits;
    private final Set<String> cardDigits;

    @Nullable
    private final String selfName;

    private TransferRules(@NonNull Set<String> accountDigits,
                          @NonNull Set<String> cardDigits,
                          @Nullable String selfName) {
        this.accountDigits = Collections.unmodifiableSet(accountDigits);
        this.cardDigits = Collections.unmodifiableSet(cardDigits);
        this.selfName = normaliseName(selfName);
    }

    /** A fresh install: no accounts registered, so no transfer can be proved. */
    @NonNull
    public static TransferRules empty() {
        return new TransferRules(new LinkedHashSet<>(), new LinkedHashSet<>(), null);
    }

    @NonNull
    public static TransferRules of(@NonNull Collection<MyAccount> accounts,
                                   @Nullable String selfName) {
        Set<String> mine = new LinkedHashSet<>();
        Set<String> cards = new LinkedHashSet<>();
        for (MyAccount account : accounts) {
            String digits = MyAccount.digitsOf(account.maskDigits);
            if (digits.length() < MIN_MASK_DIGITS) {
                // Too short to identify anything. Dropped rather than trusted.
                continue;
            }
            if (account.card) {
                cards.add(digits);
            } else {
                mine.add(digits);
            }
        }
        return new TransferRules(mine, cards, selfName);
    }

    /**
     * False when nothing has been registered, which is not a failure: it means
     * the question cannot be answered yet and every transaction stays an
     * expense until the user says which accounts are theirs.
     */
    public boolean canMatch() {
        return !accountDigits.isEmpty() || !cardDigits.isEmpty() || selfName != null;
    }

    public boolean isMyAccount(@Nullable String mask) {
        return matchesAny(accountDigits, mask);
    }

    public boolean isMyCard(@Nullable String mask) {
        return matchesAny(cardDigits, mask);
    }

    public boolean isMine(@Nullable String mask) {
        return isMyAccount(mask) || isMyCard(mask);
    }

    /** The card label a bill-payment debit can be attributed to, if any. */
    @Nullable
    public String cardDigitsMatching(@Nullable String text) {
        if (text == null) {
            return null;
        }
        for (String card : cardDigits) {
            if (text.contains(card)) {
                return card;
            }
        }
        return null;
    }

    /**
     * Whether a counterparty is the account holder themselves, allowing for
     * the bank having truncated the name.
     */
    public boolean namesSelf(@Nullable String counterparty) {
        String other = normaliseName(counterparty);
        if (selfName == null || other == null) {
            return false;
        }
        int shared = Math.min(selfName.length(), other.length());
        if (shared < MIN_NAME_PREFIX) {
            return false;
        }
        return selfName.startsWith(other) || other.startsWith(selfName);
    }

    public boolean hasSelfName() {
        return selfName != null;
    }

    private static boolean matchesAny(@NonNull Set<String> known, @Nullable String mask) {
        String digits = MyAccount.digitsOf(mask);
        if (digits.length() < MIN_MASK_DIGITS) {
            return false;
        }
        for (String candidate : known) {
            // Either may be the shorter: the stored mask can carry more digits
            // than a Canara alert reveals, or fewer than an Axis one.
            if (digits.endsWith(candidate) || candidate.endsWith(digits)) {
                return true;
            }
        }
        return false;
    }

    /** Letters and single spaces, upper case. Punctuation and titles of address drop out. */
    @Nullable
    @VisibleForTesting
    public static String normaliseName(@Nullable String name) {
        if (name == null) {
            return null;
        }
        String cleaned = name.toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        return cleaned.isEmpty() ? null : cleaned;
    }

    @NonNull
    @Override
    public String toString() {
        return "accounts=" + accountDigits.size()
                + " cards=" + cardDigits.size()
                + " selfName=" + (selfName == null ? "unset" : "set");
    }
}
