package com.daybook.days;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

/** Output port for stored days. */
public interface DayRepository {

    Optional<DayRecord> find(String userId, LocalDate date);

    /** Stored days between {@code from} and {@code to} (both inclusive), keyed by date. */
    Map<LocalDate, DayRecord> findBetween(String userId, LocalDate from, LocalDate to);
}
