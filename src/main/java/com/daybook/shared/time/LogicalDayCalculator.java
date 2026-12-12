package com.daybook.shared.time;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/**
 * Computes the user's logical day from their time zone and cut-off time.
 *
 * <ul>
 *   <li>Cut-off before noon (e.g. 00:00, 01:00): the day ends early the next morning.</li>
 *   <li>Cut-off at or after noon (e.g. 23:00): the day ends that same evening.</li>
 * </ul>
 */
public final class LogicalDayCalculator {

    private static final LocalTime NOON = LocalTime.NOON;

    private LogicalDayCalculator() {
    }

    /** Logical day that contains {@code now} for the given time zone and cut-off. */
    public static LocalDate logicalDate(Instant now, ZoneId zone, LocalTime cutoff) {
        LocalDateTime local = LocalDateTime.ofInstant(now, zone);
        LocalDate calendarDate = local.toLocalDate();
        LocalTime time = local.toLocalTime();
        if (endsNextMorning(cutoff)) {
            return time.isBefore(cutoff) ? calendarDate.minusDays(1) : calendarDate;
        }
        return time.isBefore(cutoff) ? calendarDate : calendarDate.plusDays(1);
    }

    /** Exact instant at which the logical day {@code date} closes. Handles DST transitions. */
    public static Instant closesAt(LocalDate date, ZoneId zone, LocalTime cutoff) {
        LocalDate closingDate = endsNextMorning(cutoff) ? date.plusDays(1) : date;
        return ZonedDateTime.of(closingDate, cutoff, zone).toInstant();
    }

    /** Last instant at which a closed day can still be edited. */
    public static Instant editableUntil(Instant closesAt, int correctionWindowDays) {
        return closesAt.plus(Duration.ofDays(correctionWindowDays));
    }

    private static boolean endsNextMorning(LocalTime cutoff) {
        return cutoff.isBefore(NOON);
    }
}
