package com.daybook.days;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Stored state of a day ({@code SK=DAY#{date}}). Created the first time something is
 * written for that day; only manual closes and corrections are persisted.
 */
public record DayRecord(
        LocalDate date,
        Instant closesAt,
        Instant closedManuallyAt,
        Instant correctedAt,
        long version) {
}
