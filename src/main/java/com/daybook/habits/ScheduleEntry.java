package com.daybook.habits;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;

/**
 * Days on which a habit applies, valid from {@code from} until the next entry.
 * Changing a habit's days appends a new entry, so past days keep their original schedule.
 */
public record ScheduleEntry(LocalDate from, ScheduleType type, Set<DayOfWeek> days) {

    public enum ScheduleType {
        DAILY, WEEKDAYS, CUSTOM
    }

    private static final Set<DayOfWeek> WEEKDAYS =
            EnumSet.of(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);

    public ScheduleEntry {
        days = days == null || days.isEmpty() ? Set.of() : Set.copyOf(days);
    }

    public boolean appliesOn(DayOfWeek dayOfWeek) {
        return switch (type) {
            case DAILY -> true;
            case WEEKDAYS -> WEEKDAYS.contains(dayOfWeek);
            case CUSTOM -> days.contains(dayOfWeek);
        };
    }
}
