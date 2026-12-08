package com.shivankar.organiseeverything.data.transfer;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.MyAccount;
import com.shivankar.organiseeverything.data.parse.Direction;
import com.shivankar.organiseeverything.data.parse.ParsedTransaction;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Decides whether a parsed transaction is spending, or money moving between
 * the user's own accounts.
 *
 * <p>Three strategies, strongest first, because a wrong answer is expensive in
 * both directions: a missed transfer inflates every total, and a false match
 * silently deletes a real expense from them.
 *
 * <ol>
 *   <li><b>UPI reference.</b> Both legs of one transfer carry the same
 *       reference — the debit leaving one account and the credit arriving in
 *       the other. Exact, and it needs no time window at all, which is why it
 *       is first. This is the design's main assumption and is still unproven
 *       against a real matched pair.</li>
 *   <li><b>Counterparty name.</b> A self-transfer credit names the payer with
 *       the account holder's own name. This survives a credit alert that lags
 *       the debit by hours, where the window strategy would not.</li>
 *   <li><b>Amount and window.</b> Same amount, opposite direction, two
 *       different accounts of mine, within an hour. A last resort: it is the
 *       only one that can match two unrelated transactions, so it demands
 *       registered masks on both sides.</li>
 * </ol>
 *
 * <p>Bill payments are checked before any of them, being structural rather
 * than a match: a debit from an account of mine that names a card of mine is
 * settling that card, whose spends have already been counted.
 */
public class TransferClassifier {

    /** The last-resort window. Wide enough for a slow credit alert, narrow enough to stay rare. */
    @VisibleForTesting
    public static final long WINDOW_MILLIS = TimeUnit.MINUTES.toMillis(60);

    private final TransferRules rules;
    private final ExpenseLookup lookup;

    public TransferClassifier(@NonNull TransferRules rules, @NonNull ExpenseLookup lookup) {
        this.rules = rules;
        this.lookup = lookup;
    }

    @NonNull
    public TransferRules rules() {
        return rules;
    }

    @NonNull
    public Classification classify(@NonNull ParsedTransaction parsed, long receivedAt) {
        if (!rules.canMatch()) {
            // Not a failure: the app has not been told which accounts are the
            // user's, so it declines to guess and everything stays spending.
            return Classification.expense("no accounts registered");
        }

        Classification bill = billPayment(parsed);
        if (bill != null) {
            return bill;
        }

        Classification byReference = matchByReference(parsed);
        if (byReference != null) {
            return byReference;
        }

        Classification byName = matchBySelfName(parsed);
        if (byName != null) {
            return byName;
        }

        Classification byWindow = matchByAmountAndWindow(parsed, receivedAt);
        if (byWindow != null) {
            return byWindow;
        }

        return Classification.expense("no transfer match");
    }

    @Nullable
    private Classification billPayment(@NonNull ParsedTransaction parsed) {
        if (parsed.direction != Direction.DEBIT || !rules.isMyAccount(parsed.accountMask)) {
            return null;
        }
        String card = rules.cardDigitsMatching(parsed.counterparty);
        if (card == null) {
            return null;
        }
        return Classification.billPayment("settles own card ending " + card);
    }

    @Nullable
    private Classification matchByReference(@NonNull ParsedTransaction parsed) {
        String reference = trimmedOrNull(parsed.reference);
        if (reference == null || !isMineOrUnnamed(parsed.accountMask)) {
            return null;
        }
        List<Expense> candidates = lookup.byReference(reference);
        for (Expense other : candidates) {
            if (other.direction == parsed.direction) {
                // The same leg read twice, not the opposite leg. Dedupe handles it.
                continue;
            }
            if (!isMineOrUnnamed(other.accountMask)) {
                continue;
            }
            return Classification.transfer(
                    "UPI reference " + reference + " on both legs", other.id);
        }
        return null;
    }

    @Nullable
    private Classification matchBySelfName(@NonNull ParsedTransaction parsed) {
        if (!rules.namesSelf(parsed.counterparty) || !rules.isMine(parsed.accountMask)) {
            return null;
        }
        return Classification.transfer("counterparty is the account holder", null);
    }

    @Nullable
    private Classification matchByAmountAndWindow(@NonNull ParsedTransaction parsed,
                                                  long receivedAt) {
        if (!rules.isMyAccount(parsed.accountMask)) {
            return null;
        }
        Direction opposite = parsed.direction == Direction.DEBIT
                ? Direction.CREDIT
                : Direction.DEBIT;

        List<Expense> candidates = lookup.inWindow(
                parsed.amountPaise,
                opposite,
                receivedAt - WINDOW_MILLIS,
                receivedAt + WINDOW_MILLIS);

        for (Expense other : candidates) {
            if (!rules.isMyAccount(other.accountMask)) {
                continue;
            }
            if (sameAccount(parsed.accountMask, other.accountMask)) {
                // One account cannot transfer to itself; this is a reversal or
                // a re-credit, and both sides are real movements of money.
                continue;
            }
            return Classification.transfer(
                    "same amount, opposite direction, within "
                            + TimeUnit.MILLISECONDS.toMinutes(WINDOW_MILLIS) + " minutes",
                    other.id);
        }
        return null;
    }

    /**
     * True when the mask is a registered account, and also when the message
     * carried no mask at all.
     *
     * <p>A missing mask is absence of evidence, not evidence of a stranger:
     * every message this app reads is an alert addressed to the user, so a
     * reference appearing as both a debit and a credit cannot be anyone
     * else's pair. A mask that <em>is</em> present and is not registered is
     * treated as not mine, which is the case this distinction protects.
     */
    private boolean isMineOrUnnamed(@Nullable String mask) {
        return MyAccount.digitsOf(mask).isEmpty() || rules.isMine(mask);
    }

    private static boolean sameAccount(@Nullable String one, @Nullable String other) {
        String a = MyAccount.digitsOf(one);
        String b = MyAccount.digitsOf(other);
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        return a.endsWith(b) || b.endsWith(a);
    }

    @Nullable
    private static String trimmedOrNull(@Nullable String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
