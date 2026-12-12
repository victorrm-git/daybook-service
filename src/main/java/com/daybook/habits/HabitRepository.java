package com.daybook.habits;

import com.daybook.habits.StreakCalculator.StreakState;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Output port for habit persistence. */
public interface HabitRepository {

    List<Habit> findAll(String userId);

    Optional<Habit> findById(String userId, String habitId);

    void insert(String userId, Habit habit);

    /**
     * Updates name, icon, colour, schedule and status if the stored version is {@code habit.version() - 1}.
     *
     * @return {@code false} if the version did not match (concurrent modification)
     */
    boolean update(String userId, Habit habit);

    void saveLogs(String userId, LocalDate date, Map<String, Boolean> doneByHabitId, Instant now);

    /** All logs of a habit: date → done. */
    Map<LocalDate, Boolean> findLogs(String userId, String habitId);

    void saveStreak(String userId, String habitId, StreakState streak);
}
