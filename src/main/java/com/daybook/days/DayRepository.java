package com.daybook.days;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

/** Output port for stored days. */
public interface DayRepository {

    Optional<DayRecord> find(String userId, LocalDate date);

    /** Stored days between {@code from} and {@code to} (both inclusive), keyed by date. */
    Map<LocalDate, DayRecord> findBetween(String userId, LocalDate from, LocalDate to);

    /**
     * Creates the day if it does not exist (keeping an existing {@code closesAt}) and, if
     * {@code correctedAt} is not null, marks it as corrected.
     */
    void touch(String userId, LocalDate date, Instant closesAt, Instant correctedAt);

    /**
     * Records a manual close. Fails (returns {@code false}) if the day was already closed manually
     * or if {@code closedAt} is not before the day's closing instant.
     */
    boolean closeManually(String userId, LocalDate date, Instant closesAt, Instant closedAt);
}
