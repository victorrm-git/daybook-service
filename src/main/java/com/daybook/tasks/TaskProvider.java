package com.daybook.tasks;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Port for the daily tasks. The MVP stores them in DynamoDB; a Google Tasks adapter can be
 * plugged in later without touching the callers.
 */
public interface TaskProvider {

    int MAX_TASKS_PER_DAY = 3;

    /** Tasks of {@code date}, ordered by position. */
    List<DayTask> tasksFor(String userId, LocalDate date);

    /** Replaces all the tasks of {@code date} with {@code tasks} (positions 1..n). */
    void replaceTasks(String userId, LocalDate date, List<DayTask> tasks);

    /** Marks a task as completed or not. Empty if there is no task at that position. */
    Optional<DayTask> setCompleted(String userId, LocalDate date, int position, boolean completed, Instant now);
}
