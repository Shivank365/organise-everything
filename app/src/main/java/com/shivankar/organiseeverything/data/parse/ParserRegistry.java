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

    /**
     * Every family built so far.
     *
     * <p>AXISBK carries two of them. The card parser is tried first because it
     * demands a card marker and so cannot claim an account message, while the
     * account parser refuses any body carrying one: the two are mutually
     * exclusive by construction rather than by ordering, and the order is here
     * only to make the common case cheap.
     */
    @NonNull
    public static ParserRegistry withDefaults() {
        return new ParserRegistry()
                .register("AXISBK", new AxisCardParser())
                .register("AXISBK", new AxisAccountParser())
                .register("CANBNK", new CanaraParser())
                .register("HDFCBK", new HdfcCardParser())
                .register("HSBCIN", new HsbcCardParser());
    }
}
