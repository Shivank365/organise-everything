package com.shivankar.organiseeverything.data.parse;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoField;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses the date formats that turn up in Indian bank SMS.
 *
 * <p>Day comes first. {@code 06-12-26} is the sixth of December, not the
 * twelfth of June — every bank in this list writes dd-MM, and a parser that
 * hedged would silently misdate a third of the year.
 *
 * <p>Resolution is strict, so {@code 31-02-26} is rejected rather than quietly
 * rolled forward to the third of March, which is what the lenient default
 * would do.
 */
public final class DateParser {

    private DateParser() {
    }

    /** Two-digit years are read as 20xx. These messages are not from 1926. */
    private static final int CENTURY_BASE = 2000;

    private static final List<DateTimeFormatter> FORMATS = Arrays.asList(
            dayFirst("d-M-", true),      // 06-12-26
            dayFirst("d-M-", false),     // 06-12-2026
            dayFirst("d/M/", true),      // 06/12/26
            dayFirst("d/M/", false),     // 06/12/2026
            dayFirst("d-MMM-", true),    // 06-Dec-26
            dayFirst("d-MMM-", false),   // 06-Dec-2026
            dayFirst("d MMM ", true),    // 06 Dec 26
            dayFirst("d MMM ", false),   // 06 Dec 2026
            isoDateColonTime(),          // 2026-11-20:17:16:13
            isoDate());                  // 2026-12-06

    /** Candidate substrings worth attempting, so findFirst is not O(formats x positions). */
    private static final Pattern CANDIDATE = Pattern.compile(
            // The colon-time form comes first: alternation is ordered, and the
            // bare ISO date would otherwise match and throw the time away.
            "\\d{4}-\\d{2}-\\d{2}:\\d{1,2}:\\d{2}(?::\\d{2})?"
                    + "|\\d{4}-\\d{2}-\\d{2}"
                    + "|\\d{1,2}[-/]\\d{1,2}[-/]\\d{2,4}(?:,?\\s+\\d{1,2}:\\d{2}(?::\\d{2})?)?"
                    + "|\\d{1,2}[- ][A-Za-z]{3}[- ]\\d{2,4}(?:,?\\s+\\d{1,2}:\\d{2}(?::\\d{2})?)?");

    @NonNull
    private static DateTimeFormatter dayFirst(@NonNull String datePattern, boolean shortYear) {
        DateTimeFormatterBuilder builder = new DateTimeFormatterBuilder()
                .parseCaseInsensitive()
                .appendPattern(datePattern);
        if (shortYear) {
            builder.appendValueReduced(ChronoField.YEAR, 2, 2, CENTURY_BASE);
        } else {
            builder.appendPattern("uuuu");
        }
        return withOptionalTime(builder);
    }

    /**
     * HDFC's card alerts write the whole stamp as
     * {@code 2026-11-20:17:16:13}: an ISO date, then a colon where every other
     * bank puts a space. Given its own formatter rather than making the
     * separator optional everywhere, which would let a date and a time run
     * together with nothing between them.
     */
    @NonNull
    private static DateTimeFormatter isoDateColonTime() {
        return new DateTimeFormatterBuilder()
                .parseCaseInsensitive()
                .appendPattern("uuuu-MM-dd")
                .appendLiteral(':')
                .appendPattern("H:mm")
                .optionalStart()
                .appendLiteral(':')
                .appendPattern("ss")
                .optionalEnd()
                .toFormatter(Locale.ENGLISH)
                .withResolverStyle(ResolverStyle.STRICT);
    }

    @NonNull
    private static DateTimeFormatter isoDate() {
        return withOptionalTime(new DateTimeFormatterBuilder()
                .parseCaseInsensitive()
                .appendPattern("uuuu-MM-dd"));
    }

    @NonNull
    private static DateTimeFormatter withOptionalTime(@NonNull DateTimeFormatterBuilder builder) {
        return builder
                .optionalStart()
                // Axis writes "06-12-26, 21:03:32": a comma between the date
                // and the time that no other bank in this list uses.
                .optionalStart()
                .appendLiteral(',')
                .optionalEnd()
                .appendLiteral(' ')
                .appendPattern("H:mm")
                .optionalStart()
                .appendLiteral(':')
                .appendPattern("ss")
                .optionalEnd()
                .optionalEnd()
                .toFormatter(Locale.ENGLISH)
                .withResolverStyle(ResolverStyle.STRICT);
    }

    /**
     * Parses a whole string that should be nothing but a date, optionally
     * carrying a time.
     */
    @NonNull
    public static Optional<LocalDate> date(@Nullable String text) {
        return dateTime(text).map(LocalDateTime::toLocalDate);
    }

    /**
     * @return the instant named by the text, midnight when it carries no time,
     *         or empty when it is not a date this parser recognises.
     */
    @NonNull
    public static Optional<LocalDateTime> dateTime(@Nullable String text) {
        if (text == null) {
            return Optional.empty();
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty()) {
            return Optional.empty();
        }
        for (DateTimeFormatter format : FORMATS) {
            try {
                return Optional.of(format.parse(trimmed, parsed -> {
                    LocalDate day = LocalDate.from(parsed);
                    return parsed.isSupported(ChronoField.HOUR_OF_DAY)
                            ? day.atTime(
                                    parsed.get(ChronoField.HOUR_OF_DAY),
                                    parsed.get(ChronoField.MINUTE_OF_HOUR),
                                    parsed.isSupported(ChronoField.SECOND_OF_MINUTE)
                                            ? parsed.get(ChronoField.SECOND_OF_MINUTE) : 0)
                            : day.atStartOfDay();
                }));
            } catch (RuntimeException e) {
                // DateTimeParseException and the strict resolver's
                // DateTimeException both land here. Try the next format.
            }
        }
        return Optional.empty();
    }

    /** Finds the first date inside a longer message. */
    @NonNull
    public static Optional<LocalDateTime> findFirst(@Nullable String body) {
        if (body == null) {
            return Optional.empty();
        }
        Matcher m = CANDIDATE.matcher(body);
        while (m.find()) {
            Optional<LocalDateTime> parsed = dateTime(m.group());
            if (parsed.isPresent()) {
                return parsed;
            }
        }
        return Optional.empty();
    }
}
