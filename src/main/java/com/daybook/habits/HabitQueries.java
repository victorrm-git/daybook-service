package com.daybook.habits;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Public read API of the habits module. */
public interface HabitQueries {

    List<Habit> activeHabits(String userId);

    /** Logs of the given habits on {@code date}: habitId → done. Habits without a log are absent. */
    Map<String, Boolean> logsOn(String userId, LocalDate date, Collection<String> habitIds);
}
