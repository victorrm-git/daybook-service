package com.daybook.habits;

import static org.assertj.core.api.Assertions.assertThat;

import com.daybook.habits.Habit.HabitStatus;
import com.daybook.habits.ScheduleEntry.ScheduleType;
import com.daybook.habits.StreakCalculator.StreakState;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StreakCalculatorTest {

    // 2026-12-07 is a Monday.
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);

    @Test
    void countsConsecutiveDoneDaysAndKeepsTheBest() {
        Habit habit = habit(ScheduleType.DAILY, MONDAY);
        Map<LocalDate, Boolean> logs = new HashMap<>();
        logs.put(MONDAY, true);
        logs.put(MONDAY.plusDays(1), true);
        logs.put(MONDAY.plusDays(2), true);
        logs.put(MONDAY.plusDays(3), false);
        logs.put(MONDAY.plusDays(4), true);

        StreakState state = StreakCalculator.compute(habit, logs, MONDAY.plusDays(5));

        assertThat(state.lastDoneOn()).isEqualTo(MONDAY.plusDays(4));
        assertThat(state.streakAtLastDone()).isEqualTo(1);
        assertThat(state.bestStreak()).isEqualTo(3);
    }

    @Test
    void anUnmarkedPastDayBreaksTheStreak() {
        Habit habit = habit(ScheduleType.DAILY, MONDAY);
        Map<LocalDate, Boolean> logs = Map.of(MONDAY, true, MONDAY.plusDays(2), true);

        StreakState state = StreakCalculator.compute(habit, logs, MONDAY.plusDays(2));

        assertThat(state.streakAtLastDone()).isEqualTo(1);
        assertThat(state.bestStreak()).isEqualTo(1);
    }

    @Test
    void todayNotDoneYetDoesNotBreakTheStreak() {
        Habit habit = habit(ScheduleType.DAILY, MONDAY);
        Map<LocalDate, Boolean> logs = Map.of(MONDAY, true, MONDAY.plusDays(1), true, MONDAY.plusDays(2), false);

        StreakState state = StreakCalculator.compute(habit, logs, MONDAY.plusDays(2));

        assertThat(state.streakAtLastDone()).isEqualTo(2);
        assertThat(habit.withStreak(state).currentStreak(MONDAY.plusDays(2))).isEqualTo(2);
    }

    @Test
    void weekendsDoNotBreakAWeekdayHabit() {
        Habit habit = habit(ScheduleType.WEEKDAYS, MONDAY);
        Map<LocalDate, Boolean> logs = Map.of(MONDAY.plusDays(4), true, MONDAY.plusDays(7), true); // Fri, Mon

        StreakState state = StreakCalculator.compute(habit, logs, MONDAY.plusDays(7));

        assertThat(state.streakAtLastDone()).isEqualTo(2);
    }

    private static Habit habit(ScheduleType type, LocalDate createdOn) {
        return new Habit("h", "Read", null, null, HabitStatus.ACTIVE,
                List.of(new ScheduleEntry(createdOn, type, Set.of())), createdOn, null, 0, 0, 1, Instant.EPOCH);
    }
}
