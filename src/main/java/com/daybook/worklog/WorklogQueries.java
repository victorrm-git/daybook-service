package com.daybook.worklog;

import java.time.LocalDate;
import java.util.Map;
import java.util.Optional;

/** Public read API of the worklog module. */
public interface WorklogQueries {

    Optional<Worklog> find(String userId, LocalDate date);

    /** Entries between {@code from} and {@code to} (both inclusive), keyed by date. */
    Map<LocalDate, Worklog> findBetween(String userId, LocalDate from, LocalDate to);
}
