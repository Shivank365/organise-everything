package com.shivankar.organiseeverything.data.sms;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import com.shivankar.organiseeverything.data.parse.Direction;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * The key that stops a re-scan from double-counting.
 *
 * <p>Where a UPI reference is present it is the key: it is stable where a
 * timestamp is not. The entity code and direction are mixed in because both
 * legs of an internal transfer carry the <em>same</em> reference — the debit
 * out of one account and the credit into another — and collapsing them into
 * one row would destroy the pair that transfer detection depends on.
 *
 * <p>Without a reference the key falls back to the message itself. The body is
 * normalised first — whitespace collapsed, case folded — so a trivial
 * difference between two readings cannot create a second row, and the
 * timestamp is rounded to the minute because the same message read through
 * different paths can carry timestamps that differ by milliseconds.
 */
public final class MessageKey {

    private MessageKey() {
    }

    @NonNull
    public static String forTransaction(@Nullable String entityCode,
                                        @NonNull Direction direction,
                                        @Nullable String reference,
                                        @Nullable String body,
                                        long timestampMillis) {
        String code = entityCode == null ? "" : entityCode.toUpperCase(Locale.ROOT);
        if (reference != null && !reference.trim().isEmpty()) {
            return sha256(code + "|" + direction.name() + "|ref|" + reference.trim());
        }
        return sha256(code + "|" + direction.name() + "|body|"
                + normaliseBody(body) + "|" + roundToMinute(timestampMillis));
    }

    @NonNull
    public static String forReview(@Nullable String entityCode,
                                   @Nullable String body,
                                   long timestampMillis) {
        String code = entityCode == null ? "" : entityCode.toUpperCase(Locale.ROOT);
        return sha256("review|" + code + "|" + normaliseBody(body)
                + "|" + roundToMinute(timestampMillis));
    }

    /** Whitespace collapsed, case folded. */
    @NonNull
    @VisibleForTesting
    public static String normaliseBody(@Nullable String body) {
        if (body == null) {
            return "";
        }
        return body.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    @VisibleForTesting
    public static long roundToMinute(long timestampMillis) {
        long minute = TimeUnit.MINUTES.toMillis(1);
        return Math.floorDiv(timestampMillis, minute) * minute;
    }

    @NonNull
    @VisibleForTesting
    public static String sha256(@NonNull String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(Character.forDigit((b >> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 is required of every Java platform.
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
