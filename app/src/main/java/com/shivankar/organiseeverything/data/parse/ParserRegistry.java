package com.shivankar.organiseeverything.data.parse;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Routing is sender, then family, then parser: the entity code narrows the
 * candidates, and the first parser that recognises the body wins.
 */
public class ParserRegistry {

    private final Map<String, List<BankParser>> byEntityCode = new LinkedHashMap<>();

    @NonNull
    public ParserRegistry register(@NonNull String entityCode, @NonNull BankParser parser) {
        byEntityCode
                .computeIfAbsent(entityCode.toUpperCase(Locale.ROOT), key -> new ArrayList<>())
                .add(parser);
        return this;
    }

    /**
     * @return the first parser's result, or empty when no parser for this
     *         sender recognised the message. Empty means review, not failure.
     */
    @NonNull
    public Optional<ParsedTransaction> parse(@Nullable String entityCode, @Nullable String body) {
        if (entityCode == null) {
            return Optional.empty();
        }
        List<BankParser> candidates =
                byEntityCode.get(entityCode.toUpperCase(Locale.ROOT));
        if (candidates == null) {
            return Optional.empty();
        }
        for (BankParser parser : candidates) {
            Optional<ParsedTransaction> parsed = parser.parse(body);
            if (parsed.isPresent()) {
                return parsed;
            }
        }
        return Optional.empty();
    }

    /** Everything built so far. One family today; five more to come. */
    @NonNull
    public static ParserRegistry withDefaults() {
        return new ParserRegistry().register("AXISBK", new AxisAccountParser());
    }
}
