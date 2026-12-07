package com.shivankar.organiseeverything.data.sms;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reduces a sender header to its entity code.
 *
 * <p>Senders are matched on the entity code and never on the full header,
 * because one bank sends over many routes: the same account alert can arrive
 * as {@code JD-AXISBK-S} today and {@code AD-AXISBK-S} tomorrow. Matching the
 * whole string would silently lose every transaction the day a route changed.
 */
public final class SenderNormaliser {

    private SenderNormaliser() {
    }

    /** Entity codes are six characters in the DLT registry. */
    private static final int ENTITY_LENGTH = 6;

    /** JD-AXISBK-S, and the same without a suffix. */
    private static final Pattern DLT = Pattern.compile(
            "^([A-Za-z]{2})-([A-Za-z0-9]{" + ENTITY_LENGTH + "})(?:-([A-Za-z]))?$");

    /** A bare entity code with no route and no suffix. */
    private static final Pattern BARE = Pattern.compile(
            "^([A-Za-z0-9]{" + ENTITY_LENGTH + "})$");

    @NonNull
    public static NormalisedSender normalise(@Nullable String rawSender) {
        return normalise(rawSender, Collections.emptySet());
    }

    /**
     * @param knownCodes entity codes to fall back on when the header carries
     *                   no recognisable structure, as a substring match.
     */
    @NonNull
    public static NormalisedSender normalise(@Nullable String rawSender,
                                             @NonNull Collection<String> knownCodes) {
        String raw = rawSender == null ? "" : rawSender.trim();
        if (raw.isEmpty()) {
            return new NormalisedSender("", null, null, null);
        }

        Matcher dlt = DLT.matcher(raw);
        if (dlt.matches()) {
            return new NormalisedSender(raw,
                    upper(dlt.group(1)), upper(dlt.group(2)), upper(dlt.group(3)));
        }

        Matcher bare = BARE.matcher(raw);
        if (bare.matches()) {
            return new NormalisedSender(raw, null, upper(bare.group(1)), null);
        }

        // Anything else: look for a code we already know inside the header.
        // This catches the shapes the DLT pattern does not cover without
        // inventing entity codes that no bank uses.
        String haystack = raw.toUpperCase(Locale.ROOT);
        for (String code : knownCodes) {
            if (code != null && haystack.contains(code.toUpperCase(Locale.ROOT))) {
                return new NormalisedSender(raw, null, code.toUpperCase(Locale.ROOT),
                        trailingSuffix(haystack));
            }
        }
        return new NormalisedSender(raw, null, null, trailingSuffix(haystack));
    }

    /** A trailing {@code -X} on an otherwise unrecognised header. */
    @Nullable
    private static String trailingSuffix(@NonNull String upperRaw) {
        int dash = upperRaw.lastIndexOf('-');
        if (dash >= 0 && dash == upperRaw.length() - 2
                && Character.isLetter(upperRaw.charAt(upperRaw.length() - 1))) {
            return upperRaw.substring(upperRaw.length() - 1);
        }
        return null;
    }

    @Nullable
    private static String upper(@Nullable String value) {
        return value == null ? null : value.toUpperCase(Locale.ROOT);
    }
}
