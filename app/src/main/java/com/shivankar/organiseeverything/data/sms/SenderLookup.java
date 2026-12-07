package com.shivankar.organiseeverything.data.sms;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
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

    /**
     * Upper-case header text to look for, mapped to the entity code it means.
     *
     * <p>Every code maps to itself. A bank that sends from an unstructured
     * header contributes its alias text here as well, which is the only way
     * "Canara Bank" ever becomes CANBNK.
     */
    @NonNull
    default Map<String, String> matchTokens() {
        Map<String, String> tokens = new LinkedHashMap<>();
        for (String code : knownCodes()) {
            tokens.put(code, code);
        }
        return tokens;
    }

    @NonNull
    static SenderLookup of(@NonNull String... codes) {
        return of(Arrays.asList(codes));
    }

    @NonNull
    static SenderLookup of(@NonNull Collection<String> codes) {
        return withAliases(codes, Collections.emptyMap());
    }

    /**
     * @param aliasToCode upper-case header text, mapped to the entity code it
     *                    identifies. Only consulted when the structured
     *                    patterns find nothing.
     */
    @NonNull
    static SenderLookup withAliases(@NonNull Collection<String> codes,
                                    @NonNull Map<String, String> aliasToCode) {
        Set<String> upper = new HashSet<>();
        for (String code : codes) {
            if (code != null && !code.trim().isEmpty()) {
                upper.add(code.trim().toUpperCase(Locale.ROOT));
            }
        }
        Set<String> fixed = Collections.unmodifiableSet(upper);

        // Longest first, so a specific alias wins over one that is a prefix
        // of it and the result does not depend on map ordering.
        Map<String, String> tokens = new LinkedHashMap<>();
        List<String> aliases = new ArrayList<>(aliasToCode.keySet());
        aliases.sort(Comparator.comparingInt(String::length).reversed());
        for (String alias : aliases) {
            String code = aliasToCode.get(alias);
            if (alias != null && !alias.trim().isEmpty()
                    && code != null && fixed.contains(code.trim().toUpperCase(Locale.ROOT))) {
                tokens.put(alias.trim().toUpperCase(Locale.ROOT),
                        code.trim().toUpperCase(Locale.ROOT));
            }
        }
        for (String code : fixed) {
            tokens.put(code, code);
        }
        Map<String, String> fixedTokens = Collections.unmodifiableMap(tokens);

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

            @NonNull
            @Override
            public Map<String, String> matchTokens() {
                return fixedTokens;
            }
        };
    }

    /** Recognises nothing: every sender is unknown. */
    @NonNull
    static SenderLookup none() {
        return of(Collections.emptyList());
    }
}
