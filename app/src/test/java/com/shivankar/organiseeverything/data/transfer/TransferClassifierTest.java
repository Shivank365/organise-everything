package com.shivankar.organiseeverything.data.transfer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.shivankar.organiseeverything.data.Expense;
import com.shivankar.organiseeverything.data.MyAccount;
import com.shivankar.organiseeverything.data.TxnKind;
import com.shivankar.organiseeverything.data.parse.Direction;
import com.shivankar.organiseeverything.data.parse.ParsedTransaction;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Transfer detection, as plain Java: no database, no device.
 *
 * <p>Fixtures keep the shape of real alerts and invent every value. The
 * accounts are registered in the test itself, which is also how the app works
 * — nothing is ever seeded from source.
 */
public class TransferClassifierTest {

    private static final long MINUTE = 60_000L;
    private static final long NOON = 1_800_000_000_000L;

    /** An account of mine, a second account of mine, and a card of mine. */
    private static TransferRules rules() {
        return TransferRules.of(Arrays.asList(
                MyAccount.of("XX4903", "Example savings", false, 1L),
                MyAccount.of("XXX318", "Example second bank", false, 1L),
                MyAccount.of("XX7310", "Example card", true, 1L)),
                "Priya Ramanathan");
    }

    /** A lookup over a fixed list of already-stored rows. */
    private static final class FakeLookup implements ExpenseLookup {

        private final List<Expense> stored;

        FakeLookup(Expense... rows) {
            this.stored = new ArrayList<>(Arrays.asList(rows));
        }

        @Override
        public List<Expense> byReference(String reference) {
            List<Expense> hits = new ArrayList<>();
            for (Expense row : stored) {
                if (reference.equals(row.reference)) {
                    hits.add(row);
                }
            }
            return hits;
        }

        @Override
        public List<Expense> inWindow(long amountPaise, Direction direction,
                                      long fromMillis, long toMillis) {
            List<Expense> hits = new ArrayList<>();
            for (Expense row : stored) {
                if (row.amountPaise == amountPaise
                        && row.direction == direction
                        && row.occurredAt >= fromMillis
                        && row.occurredAt <= toMillis) {
                    hits.add(row);
                }
            }
            return hits;
        }
    }

    private static Expense stored(long id, Direction direction, long paise,
                                  String mask, String reference, long occurredAt) {
        Expense e = new Expense();
        e.id = id;
        e.direction = direction;
        e.amountPaise = paise;
        e.accountMask = mask;
        e.reference = reference;
        e.occurredAt = occurredAt;
        return e;
    }

    private static ParsedTransaction parsed(Direction direction, long paise, String mask,
                                            String counterparty, String reference) {
        return new ParsedTransaction("EXAMPLE", paise, direction, mask,
                counterparty, reference, null);
    }

    private static TransferClassifier with(TransferRules rules, ExpenseLookup lookup) {
        return new TransferClassifier(rules, lookup);
    }

    // --- nothing registered --------------------------------------------------

    @Test
    public void withNothingRegistered_everythingStaysAnExpense() {
        Classification out = with(TransferRules.empty(),
                new FakeLookup(stored(1, Direction.CREDIT, 500_000L, "XXX318", "123456789012", NOON)))
                .classify(parsed(Direction.DEBIT, 500_000L, "XX4903", "PRIYA RAMANATH", "123456789012"), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
        assertEquals("no accounts registered", out.reason);
        assertNull(out.matchedExpenseId);
    }

    // --- strategy 1: the UPI reference --------------------------------------

    @Test
    public void sameReferenceOnTheOppositeLeg_isATransfer() {
        Expense creditLeg = stored(7, Direction.CREDIT, 500_000L, "XXX318", "123456789012", NOON);

        Classification out = with(rules(), new FakeLookup(creditLeg))
                .classify(parsed(Direction.DEBIT, 500_000L, "XX4903", "EXAMPLE PAYEE", "123456789012"), NOON);

        assertEquals(TxnKind.TRANSFER, out.kind);
        assertEquals(Long.valueOf(7L), out.matchedExpenseId);
        assertTrue(out.reason.contains("123456789012"));
    }

    @Test
    public void referenceMatchNeedsNoTimeWindow() {
        // A credit alert that lagged the debit by two days still pairs.
        Expense creditLeg = stored(7, Direction.CREDIT, 500_000L, "XXX318",
                "123456789012", NOON - 2 * 24 * 60 * MINUTE);

        Classification out = with(rules(), new FakeLookup(creditLeg))
                .classify(parsed(Direction.DEBIT, 500_000L, "XX4903", null, "123456789012"), NOON);

        assertEquals(TxnKind.TRANSFER, out.kind);
    }

    @Test
    public void sameReferenceOnTheSameDirection_isNotAPair() {
        // The same leg read twice is a duplicate, which the unique index owns.
        Expense sameLeg = stored(7, Direction.DEBIT, 500_000L, "XX4903", "123456789012", NOON);

        Classification out = with(rules(), new FakeLookup(sameLeg))
                .classify(parsed(Direction.DEBIT, 500_000L, "XX4903", null, "123456789012"), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
    }

    @Test
    public void sameReferenceAgainstAnAccountThatIsNotMine_isNotATransfer() {
        Expense strangersLeg = stored(7, Direction.CREDIT, 500_000L, "XX9999", "123456789012", NOON);

        Classification out = with(rules(), new FakeLookup(strangersLeg))
                .classify(parsed(Direction.DEBIT, 500_000L, "XX4903", null, "123456789012"), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
    }

    @Test
    public void aLegWithNoMaskAtAll_stillPairsOnTheReference() {
        // Absence of a mask is absence of evidence: every message the app reads
        // is an alert addressed to the user, so the pair cannot be a stranger's.
        Expense maskless = stored(7, Direction.CREDIT, 500_000L, null, "123456789012", NOON);

        Classification out = with(rules(), new FakeLookup(maskless))
                .classify(parsed(Direction.DEBIT, 500_000L, "XX4903", null, "123456789012"), NOON);

        assertEquals(TxnKind.TRANSFER, out.kind);
        assertEquals(Long.valueOf(7L), out.matchedExpenseId);
    }

    @Test
    public void aReferenceWithNoStoredCounterLeg_staysAnExpense() {
        Classification out = with(rules(), new FakeLookup())
                .classify(parsed(Direction.DEBIT, 500_000L, "XX4903", "EXAMPLE STORE", "123456789012"), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
        assertEquals("no transfer match", out.reason);
    }

    // --- strategy 2: the counterparty name ---------------------------------

    @Test
    public void aCreditNamingTheAccountHolder_isATransfer() {
        Classification out = with(rules(), new FakeLookup())
                .classify(parsed(Direction.CREDIT, 500_000L, "XXX318", "PRIYA RAMANATH", null), NOON);

        assertEquals(TxnKind.TRANSFER, out.kind);
        assertEquals("counterparty is the account holder", out.reason);
        assertNull("no stored leg was found, only a name", out.matchedExpenseId);
    }

    @Test
    public void aCreditNamingSomeoneElse_isAnExpense() {
        Classification out = with(rules(), new FakeLookup())
                .classify(parsed(Direction.CREDIT, 500_000L, "XXX318", "EXAMPLE EMPLOYER", null), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
    }

    @Test
    public void ownNameAgainstAnAccountThatIsNotMine_isNotATransfer() {
        Classification out = with(rules(), new FakeLookup())
                .classify(parsed(Direction.CREDIT, 500_000L, "XX9999", "PRIYA RAMANATH", null), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
    }

    // --- strategy 3: amount and window -------------------------------------

    @Test
    public void sameAmountOppositeDirectionWithinTheHour_isATransfer() {
        Expense creditLeg = stored(9, Direction.CREDIT, 500_000L, "XXX318", null, NOON + 5 * MINUTE);

        Classification out = with(rules(), new FakeLookup(creditLeg))
                .classify(parsed(Direction.DEBIT, 500_000L, "XX4903", "EXAMPLE PAYEE", null), NOON);

        assertEquals(TxnKind.TRANSFER, out.kind);
        assertEquals(Long.valueOf(9L), out.matchedExpenseId);
        assertTrue(out.reason.contains("60 minutes"));
    }

    @Test
    public void sameAmountOutsideTheWindow_isAnExpense() {
        Expense creditLeg = stored(9, Direction.CREDIT, 500_000L, "XXX318", null, NOON + 61 * MINUTE);

        Classification out = with(rules(), new FakeLookup(creditLeg))
                .classify(parsed(Direction.DEBIT, 500_000L, "XX4903", null, null), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
    }

    @Test
    public void sameAccountBothSides_isNotATransferToItself() {
        // A reversal or a re-credit on one account: both sides are real.
        Expense creditLeg = stored(9, Direction.CREDIT, 500_000L, "XX4903", null, NOON + MINUTE);

        Classification out = with(rules(), new FakeLookup(creditLeg))
                .classify(parsed(Direction.DEBIT, 500_000L, "XX4903", null, null), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
    }

    @Test
    public void aDifferentAmountInTheWindow_isAnExpense() {
        Expense creditLeg = stored(9, Direction.CREDIT, 499_900L, "XXX318", null, NOON + MINUTE);

        Classification out = with(rules(), new FakeLookup(creditLeg))
                .classify(parsed(Direction.DEBIT, 500_000L, "XX4903", null, null), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
    }

    @Test
    public void theWindowStrategyNeedsARegisteredMask() {
        Expense creditLeg = stored(9, Direction.CREDIT, 500_000L, "XXX318", null, NOON + MINUTE);

        Classification out = with(rules(), new FakeLookup(creditLeg))
                .classify(parsed(Direction.DEBIT, 500_000L, null, null, null), NOON);

        assertEquals("the weakest strategy must not run on no evidence", TxnKind.EXPENSE, out.kind);
    }

    // --- bill payments ------------------------------------------------------

    @Test
    public void aDebitSettlingOwnCard_isABillPayment() {
        Classification out = with(rules(), new FakeLookup())
                .classify(parsed(Direction.DEBIT, 1_499_00L, "XX4903",
                        "Payment to card XX7310", null), NOON);

        assertEquals(TxnKind.BILL_PAYMENT, out.kind);
        assertTrue(out.reason.contains("7310"));
    }

    @Test
    public void aDebitToSomeoneElsesCardDigits_isAnExpense() {
        Classification out = with(rules(), new FakeLookup())
                .classify(parsed(Direction.DEBIT, 1_499_00L, "XX4903",
                        "Payment to card XX9999", null), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
    }

    @Test
    public void aCreditMentioningOwnCard_isNotABillPayment() {
        // A refund onto the card is money coming back, not a settlement.
        Classification out = with(rules(), new FakeLookup())
                .classify(parsed(Direction.CREDIT, 1_499_00L, "XX4903",
                        "Refund from card XX7310", null), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
    }

    @Test
    public void billPaymentOutranksTheWindowStrategy() {
        // Both could fire; the structural answer is the better one, and it
        // names the card instead of guessing at a pair.
        Expense creditLeg = stored(9, Direction.CREDIT, 1_499_00L, "XXX318", null, NOON + MINUTE);

        Classification out = with(rules(), new FakeLookup(creditLeg))
                .classify(parsed(Direction.DEBIT, 1_499_00L, "XX4903",
                        "Payment to card XX7310", null), NOON);

        assertEquals(TxnKind.BILL_PAYMENT, out.kind);
    }

    // --- ordering -----------------------------------------------------------

    @Test
    public void theReferenceOutranksTheWindow_whenBothCouldFire() {
        Expense byReference = stored(11, Direction.CREDIT, 500_000L, "XXX318", "123456789012", NOON);
        Expense byWindow = stored(12, Direction.CREDIT, 500_000L, "XXX318", null, NOON + MINUTE);

        Classification out = with(rules(), new FakeLookup(byReference, byWindow))
                .classify(parsed(Direction.DEBIT, 500_000L, "XX4903", null, "123456789012"), NOON);

        assertEquals(Long.valueOf(11L), out.matchedExpenseId);
    }

    @Test
    public void anOrdinaryPurchase_isLeftAlone() {
        Classification out = with(rules(), new FakeLookup())
                .classify(parsed(Direction.DEBIT, 124_950L, "XX7310", "EXAMPLE GENERAL STORE", null), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
        assertTrue(out.countsAsSpending());
    }

    @Test
    public void classificationOfASalaryCredit_isAnExpenseRecord() {
        Classification out = with(rules(), new FakeLookup())
                .classify(parsed(Direction.CREDIT, 10_751_618L, "XX4903", "EXAMPLE EMPLOYER", null), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
        assertTrue(out.countsAsSpending());
    }

    @Test
    public void emptyReferenceString_doesNotPairWithEverything() {
        // A different amount, so the window strategy cannot fire and this
        // test is actually about the blank reference.
        Expense blankRef = stored(7, Direction.CREDIT, 499_900L, "XXX318", "", NOON);

        Classification out = with(rules(), new FakeLookup(blankRef))
                .classify(parsed(Direction.DEBIT, 500_000L, "XX4903", null, "   "), NOON);

        assertEquals(TxnKind.EXPENSE, out.kind);
    }

    @Test
    public void unmodifiableRulesList_isSafeToReuse() {
        TransferRules rules = TransferRules.of(Collections.unmodifiableList(
                Collections.singletonList(MyAccount.of("XX4903", "Example", false, 1L))), null);

        assertTrue(rules.isMyAccount("XX4903"));
    }
}
