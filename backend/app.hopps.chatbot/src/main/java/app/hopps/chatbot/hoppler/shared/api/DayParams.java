package app.hopps.chatbot.hoppler.shared.api;

import jakarta.ws.rs.BadRequestException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

/**
 * Days as query parameters. They arrive as text ({@code 2026-12-20}) because the generated client sends a full
 * timestamp for a date type, which a {@link LocalDate} parameter would refuse.
 */
public final class DayParams {

    private DayParams() {
    }

    /**
     * @return the first moment of the day (UTC), or {@code null} when no day is given
     *
     * @throws BadRequestException
     *             when the text is not a day like {@code 2026-12-20}
     */
    public static Instant startOf(String name, String day) {
        LocalDate date = parse(name, day);
        return date == null ? null : date.atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    /**
     * @return the first moment after the day (UTC), so that a range includes the whole last day, or {@code null} when
     *         no day is given
     *
     * @throws BadRequestException
     *             when the text is not a day like {@code 2026-12-20}
     */
    public static Instant endOf(String name, String day) {
        LocalDate date = parse(name, day);
        return date == null ? null : date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
    }

    private static LocalDate parse(String name, String day) {
        if (day == null || day.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(day.strip());
        } catch (DateTimeParseException e) {
            throw new BadRequestException(name + " must be a day like 2026-12-20");
        }
    }
}
