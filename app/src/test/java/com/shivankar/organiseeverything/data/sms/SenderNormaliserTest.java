package com.shivankar.organiseeverything.data.sms;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

public class SenderNormaliserTest {

    @Test
    public void splitsAFullDltHeader() {
        NormalisedSender s = SenderNormaliser.normalise("JD-AXISBK-S");

        assertEquals("JD", s.route);
        assertEquals("AXISBK", s.entityCode);
        assertEquals("S", s.categorySuffix);
    }

    @Test
    public void theRouteChangesButTheEntityCodeDoesNot() {
        // This is the entire reason senders are not matched whole.
        assertEquals("AXISBK", SenderNormaliser.normalise("JD-AXISBK-S").entityCode);
        assertEquals("AXISBK", SenderNormaliser.normalise("AD-AXISBK-S").entityCode);
        assertEquals("AXISBK", SenderNormaliser.normalise("VM-AXISBK-T").entityCode);
    }

    @Test
    public void handlesAHeaderWithNoCategorySuffix() {
        NormalisedSender s = SenderNormaliser.normalise("JD-CANBNK");

        assertEquals("CANBNK", s.entityCode);
        assertNull(s.categorySuffix);
        assertFalse(s.isPromotional());
    }

    @Test
    public void handlesABareEntityCode() {
        NormalisedSender s = SenderNormaliser.normalise("HDFCBK");

        assertEquals("HDFCBK", s.entityCode);
        assertNull(s.route);
        assertNull(s.categorySuffix);
    }

    @Test
    public void upperCasesWhateverArrives() {
        assertEquals("AXISBK", SenderNormaliser.normalise("jd-axisbk-s").entityCode);
        assertEquals("S", SenderNormaliser.normalise("jd-axisbk-s").categorySuffix);
    }

    @Test
    public void trimsSurroundingWhitespace() {
        assertEquals("HSBCIN", SenderNormaliser.normalise("  JM-HSBCIN-S  ").entityCode);
    }

    @Test
    public void thePromotionalSuffixIsRecognisedOnTheSuffixAlone() {
        assertTrue(SenderNormaliser.normalise("JD-AXISBK-P").isPromotional());
        assertFalse(SenderNormaliser.normalise("JD-AXISBK-S").isPromotional());
        assertFalse(SenderNormaliser.normalise("JD-AXISBK-T").isPromotional());
        assertFalse(SenderNormaliser.normalise("JD-AXISBK").isPromotional());
    }

    @Test
    public void fallsBackToASubstringMatchOnAKnownCode() {
        NormalisedSender s = SenderNormaliser.normalise(
                "AXISBKALERTS", Arrays.asList("AXISBK", "CANBNK"));

        assertEquals("AXISBK", s.entityCode);
    }

    @Test
    public void withoutKnownCodesAnUnstructuredHeaderYieldsNoEntity() {
        NormalisedSender s = SenderNormaliser.normalise("AXISBKALERTS");

        assertNull(s.entityCode);
        assertFalse(s.hasEntityCode());
    }

    @Test
    public void unrecognisedHeadersStillSurfaceATrailingSuffix() {
        // So a promotional message from an unknown sender is still caught.
        NormalisedSender s = SenderNormaliser.normalise("SOMETHINGLONG-P");

        assertNull(s.entityCode);
        assertTrue(s.isPromotional());
    }

    @Test
    public void handlesNullAndEmpty() {
        assertNull(SenderNormaliser.normalise(null).entityCode);
        assertEquals("", SenderNormaliser.normalise(null).raw);
        assertNull(SenderNormaliser.normalise("").entityCode);
        assertNull(SenderNormaliser.normalise("   ").entityCode);
    }

    @Test
    public void aSixDigitShortcodeIsReadAsAnEntityCodeButWillNotBeKnown() {
        NormalisedSender s = SenderNormaliser.normalise("567676");

        assertEquals("567676", s.entityCode);
        assertFalse(SenderLookup.of("AXISBK").isKnown(s.entityCode));
    }

    @Test
    public void keepsTheRawHeaderForDisplay() {
        assertEquals("JD-AXISBK-S", SenderNormaliser.normalise("JD-AXISBK-S").raw);
    }
}
