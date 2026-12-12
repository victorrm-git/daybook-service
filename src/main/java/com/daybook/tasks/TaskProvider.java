package com.daybook.tasks;

import java.time.LocalDate;
import java.util.List;

/**
 * Port for the daily tasks. The MVP stores them in DynamoDB; a Google Tasks adapter can be
 * plugged in later without touching the callers.
 */
public interface TaskProvider {

    int MAX_TASKS_PER_DAY = 3;

    /** Tasks of {@code date}, ordered by position. */
    List<DayTask> tasksFor(String userId, LocalDate date);
}
