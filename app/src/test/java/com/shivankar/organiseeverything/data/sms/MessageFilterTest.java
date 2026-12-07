package com.shivankar.organiseeverything.data.sms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Fixtures keep the shape of real bank messages and invent every value: no
 * real amount, card number, account number or merchant appears here.
 */
public class MessageFilterTest {

    private final MessageFilter filter = new MessageFilter(
            SenderLookup.of("AXISBK", "CANBNK", "HDFCBK", "HSBCIN"));

    private FilterDecision decide(String sender, String body) {
        return filter.decide(sender, body);
    }

    // ---------- the three exit criteria for this phase ----------

    @Test
    public void theOtpFixtureIsDiscarded() {
        // Structurally this is a spend alert: amount, masked card, merchant,
        // timestamp, correct transactional sender. Parsing it would book a
        // charge that has not happened, and keeping it would store an OTP.
        String body = "912345 is SECRET OTP for txn of INR 1499.00 on Axis Bank card "
                + "XX9911 at EXAMPLE STORE on 06-12-26 21:03:32. OTP valid for 5 mins. "
                + "Please do not share this OTP.";

        FilterDecision decision = decide("JD-AXISBK-S", body);

        assertEquals(FilterOutcome.DISCARD, decision.outcome);
        assertTrue(decision.isDiscard());
    }

    @Test
    public void theMandateFixtureIsRejectedToReviewRatherThanParsed() {
        // AutoPay activation: no money has moved. The charge arrives later as
        // its own alert, and that one is the expense.
        String body = "AutoPay activation successful for Airtel Axis Bank Credit Card "
                + "XX9911. Txn amt: INR 1499.00, Max limit: INR 5000.00. We will inform "
                + "you before any future debit.";

        FilterDecision decision = decide("JD-AXISBK-S", body);

        assertEquals(FilterOutcome.REVIEW, decision.outcome);
        assertTrue(decision.reason.contains("mandate"));
    }

    @Test
    public void anUnknownTransactionalSenderLandsInTheReviewBucket() {
        String body = "INR 750.00 debited from a/c XX1234 on 06-12-26. Avl bal INR 12,500.00.";

        FilterDecision decision = decide("JX-NEWBNK-S", body);

        assertEquals(FilterOutcome.REVIEW, decision.outcome);
        assertEquals("unknown sender", decision.reason);
        assertEquals("NEWBNK", decision.sender.entityCode);
    }

    // ---------- discard rules ----------

    @Test
    public void aPromotionalSuffixIsDiscardedWhoeverSentIt() {
        FilterDecision decision = decide("JD-AXISBK-P",
                "Get a pre-approved personal loan of INR 5,00,000 credited instantly. Apply now.");

        assertEquals(FilterOutcome.DISCARD, decision.outcome);
        assertTrue(decision.reason.contains("promotional"));
    }

    @Test
    public void aSixDigitCodeAtTheStartIsDiscardedEvenWithoutTheWordOtp() {
        FilterDecision decision = decide("JD-HDFCBK-S",
                "432198 is your verification code for HDFC Bank NetBanking.");

        assertEquals(FilterOutcome.DISCARD, decision.outcome);
    }

    @Test
    public void otpLanguageIsDiscardedEvenWhenTheCodeIsNotAtTheStart() {
        FilterDecision decision = decide("JD-HSBCIN-S",
                "Your One Time Password for the transaction is 778899. Do not share it.");

        assertEquals(FilterOutcome.DISCARD, decision.outcome);
    }

    @Test
    public void anOtpFromAKnownSenderIsNeverAccepted() {
        // Rule order matters: discard runs before the known-sender check.
        FilterDecision decision = decide("JD-AXISBK-S",
                "556677 is SECRET OTP for txn of INR 100.00. Do not share this OTP.");

        assertEquals(FilterOutcome.DISCARD, decision.outcome);
    }

    @Test
    public void chatterFromAnUnknownSenderIsDiscardedNotReviewed() {
        // Otherwise the review bucket fills with noise and stops being read.
        FilterDecision decision = decide("VM-SOMEAP-S", "Your order has been delivered.");

        assertEquals(FilterOutcome.DISCARD, decision.outcome);
        assertEquals("not a transactional message", decision.reason);
    }

    @Test
    public void anAmountWithoutMoneyMovingIsNotEnoughToReview() {
        FilterDecision decision = decide("VM-SOMEAP-S", "Your bill of INR 500.00 is ready.");

        assertEquals(FilterOutcome.DISCARD, decision.outcome);
    }

    @Test
    public void moneyMovingWithoutAnAmountIsNotEnoughToReview() {
        FilterDecision decision = decide("VM-SOMEAP-S", "Your account has been debited.");

        assertEquals(FilterOutcome.DISCARD, decision.outcome);
    }

    // ---------- accept ----------

    @Test
    public void aKnownSenderTransactionIsAccepted() {
        FilterDecision decision = decide("JD-AXISBK-S",
                "INR 450.00 debited from A/c XX9911 on 06-12-26. Avl Bal INR 10,000.00.");

        assertEquals(FilterOutcome.ACCEPT, decision.outcome);
        assertTrue(decision.reason.contains("AXISBK"));
    }

    @Test
    public void anAutoPayDebitAlertIsAcceptedBecauseMoneyActuallyMoved() {
        // Gated on the lifecycle words, not on the word AutoPay: this one is
        // a real expense and must not be swept into review with the mandates.
        FilterDecision decision = decide("JD-AXISBK-S",
                "AutoPay debit of INR 1499.00 on Airtel Axis Bank Credit Card XX9911 "
                        + "on 06-12-26.");

        assertEquals(FilterOutcome.ACCEPT, decision.outcome);
    }

    @Test
    public void mandateCancellationIsAlsoRejectedToReview() {
        FilterDecision decision = decide("JD-HDFCBK-S",
                "Your e-mandate for EXAMPLE SERVICE has been cancelled successfully.");

        assertEquals(FilterOutcome.REVIEW, decision.outcome);
    }

    @Test
    public void theRouteOnAKnownSenderIsIrrelevant() {
        String body = "INR 450.00 debited from A/c XX9911 on 06-12-26.";

        assertEquals(FilterOutcome.ACCEPT, decide("JD-CANBNK-S", body).outcome);
        assertEquals(FilterOutcome.ACCEPT, decide("AD-CANBNK-S", body).outcome);
        assertEquals(FilterOutcome.ACCEPT, decide("VM-CANBNK-T", body).outcome);
    }

    // ---------- degenerate input ----------

    @Test
    public void nullSenderAndBodyAreDiscardedWithoutThrowing() {
        assertEquals(FilterOutcome.DISCARD, decide(null, null).outcome);
        assertEquals(FilterOutcome.DISCARD, decide("", "").outcome);
    }

    @Test
    public void recognisesNothingWhenTheRegistryIsEmpty() {
        MessageFilter empty = new MessageFilter(SenderLookup.none());

        FilterDecision decision = empty.decide("JD-AXISBK-S",
                "INR 450.00 debited from A/c XX9911 on 06-12-26.");

        assertEquals("with an empty registry even Axis is an unknown sender",
                FilterOutcome.REVIEW, decision.outcome);
    }
}
