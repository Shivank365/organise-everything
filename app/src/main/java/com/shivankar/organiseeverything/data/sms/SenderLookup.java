package com.shivankar.organiseeverything.data.sms;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Which entity codes this app recognises.
 *
 * <p>An interface rather than the DAO itself, so the filter can be tested
 * without a database and so the registry can be handed over as a cached
 * snapshot when a message arrives.
 */
public interface SenderLookup {

    boolean isKnown(@Nullable String entityCode);

    @NonNull
    Set<String> knownCodes();

    @NonNull
    static SenderLookup of(@NonNull String... codes) {
        return of(Arrays.asList(codes));
    }

    @NonNull
    static SenderLookup of(@NonNull Collection<String> codes) {
        Set<String> upper = new HashSet<>();
        for (String code : codes) {
            if (code != null && !code.trim().isEmpty()) {
                upper.add(code.trim().toUpperCase(Locale.ROOT));
            }
        }
        Set<String> fixed = Collections.unmodifiableSet(upper);
        return new SenderLookup() {
            @Override
            public boolean isKnown(@Nullable String entityCode) {
                return entityCode != null
                        && fixed.contains(entityCode.trim().toUpperCase(Locale.ROOT));
            }

            @NonNull
            @Override
            public Set<String> knownCodes() {
                return fixed;
            }
        };
    }

    /** Recognises nothing: every sender is unknown. */
    @NonNull
    static SenderLookup none() {
        return of(Collections.emptyList());
    }
}
