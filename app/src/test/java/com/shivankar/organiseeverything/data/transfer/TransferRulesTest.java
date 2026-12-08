package com.shivankar.organiseeverything.data.transfer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.shivankar.organiseeverything.data.MyAccount;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * The rules snapshot. Every mask and name here is invented: the real ones live
 * only in the device database, which is the whole design.
 */
public class TransferRulesTest {

    private static MyAccount account(String mask, String label) {
        return MyAccount.of(mask, label, false, 1_000L);
    }

    private static MyAccount card(String mask, String label) {
        return MyAccount.of(mask, label, true, 1_000L);
    }

    private static TransferRules rules() {
        return TransferRules.of(Arrays.asList(
                account("XX4903", "Example savings"),
                account("XXX318", "Example second bank"),
                card("XX7310", "Example card"),
                card("4417", "Example rupay card")), "Priya Ramanathan");
    }

    @Test
    public void emptyRules_cannotMatchAnything() {
        TransferRules empty = TransferRules.empty();

        assertFalse("a fresh install must not claim it can detect transfers", empty.canMatch());
        assertFalse(empty.isMine("XX4903"));
        assertFalse(empty.namesSelf("PRIYA RAMANATH"));
    }

    @Test
    public void registeredAccount_isRecognisedThroughItsMask() {
        assertTrue(rules().isMyAccount("XX4903"));
        assertTrue("case and mask characters must not matter", rules().isMyAccount("xx4903"));
        assertTrue(rules().isMyAccount("A/c no. XX4903"));
    }

    @Test
    public void aCardIsNotAnAccount_andAnAccountIsNotACard() {
        TransferRules rules = rules();

        assertTrue(rules.isMyCard("XX7310"));
        assertFalse("a bill payment rule would fire on the wrong row", rules.isMyAccount("XX7310"));
        assertTrue(rules.isMyAccount("XX4903"));
        assertFalse(rules.isMyCard("XX4903"));
        assertTrue("both are still mine", rules.isMine("XX7310") && rules.isMine("XX4903"));
    }

    @Test
    public void threeDigitMask_matchesAFourDigitRegistration() {
        // Canara reveals three digits where Axis reveals four, so the suffix
        // comparison has to work in both directions.
        TransferRules rules = TransferRules.of(
                Collections.singletonList(account("0318", "Example")), null);

        assertTrue(rules.isMyAccount("Acct XXX318"));
    }

    @Test
    public void fourDigitMask_matchesAThreeDigitRegistration() {
        TransferRules rules = TransferRules.of(
                Collections.singletonList(account("XXX318", "Example")), null);

        assertTrue(rules.isMyAccount("A/c 0318"));
    }

    @Test
    public void unregisteredMask_isNotMine() {
        assertFalse(rules().isMine("XX9999"));
    }

    @Test
    public void aMaskTooShortToIdentifyAnything_isRefused() {
        TransferRules rules = TransferRules.of(
                Collections.singletonList(account("18", "Too short")), null);

        assertFalse("two digits would match half an inbox", rules.canMatch());
        assertFalse(rules.isMyAccount("18"));
    }

    @Test
    public void nullAndBlankMasks_matchNothing() {
        assertFalse(rules().isMine(null));
        assertFalse(rules().isMine(""));
        assertFalse(rules().isMine("no digits here"));
    }

    @Test
    public void truncatedOwnName_stillNamesSelf() {
        // The credit leg names the payer with the holder's name cut short.
        assertTrue(rules().namesSelf("PRIYA RAMANATH"));
        assertTrue(rules().namesSelf("Priya Ramanathan"));
        assertTrue(rules().namesSelf("PRIYA  RAMANATHAN "));
    }

    @Test
    public void aStrangerWithAShortSharedPrefix_isNotSelf() {
        assertFalse(rules().namesSelf("PRI"));
        assertFalse(rules().namesSelf("EXAMPLE STORE"));
        assertFalse(rules().namesSelf("PRIYANKA TRADERS"));
    }

    @Test
    public void withoutASelfName_noCounterpartyIsSelf() {
        TransferRules rules = TransferRules.of(
                Collections.singletonList(account("XX4903", "Example")), null);

        assertFalse(rules.hasSelfName());
        assertFalse(rules.namesSelf("PRIYA RAMANATH"));
    }

    @Test
    public void cardDigitsMatching_findsACardNamedInFreeText() {
        assertEquals("7310", rules().cardDigitsMatching("Payment to card XX7310"));
        assertNull(rules().cardDigitsMatching("EXAMPLE STORE"));
        assertNull(rules().cardDigitsMatching(null));
    }

    @Test
    public void normaliseName_dropsPunctuationAndCase() {
        assertEquals("PRIYA RAMANATHAN", TransferRules.normaliseName("priya.ramanathan"));
        assertEquals("PRIYA RAMANATHAN", TransferRules.normaliseName("  Priya   Ramanathan  "));
        assertNull(TransferRules.normaliseName("12345"));
        assertNull(TransferRules.normaliseName(null));
    }
}
