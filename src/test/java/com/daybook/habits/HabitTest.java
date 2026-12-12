package com.daybook.habits;

import static org.assertj.core.api.Assertions.assertThat;

import com.daybook.habits.Habit.HabitStatus;
import com.daybook.habits.ScheduleEntry.ScheduleType;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class HabitTest {

    // 2026-12-07 is a Monday.
    private static final LocalDate MONDAY = LocalDate.of(2026, 12, 7);
    private static final LocalDate CREATED = LocalDate.of(2026, 11, 1);

    @Test
    void keepsTheStreakWhenOnlyTodayIsPending() {
        Habit habit = daily(MONDAY.minusDays(1), 5);

        assertThat(habit.currentStreak(MONDAY)).isEqualTo(5);
    }

    @Test
    void breaksTheStreakWhenAnApplicableDayWasMissed() {
        Habit habit = daily(MONDAY.minusDays(2), 5);

        assertThat(habit.currentStreak(MONDAY)).isZero();
    }

    @Test
    void daysWhenTheHabitDoesNotApplyDoNotBreakTheStreak() {
        // Weekdays only, done on Friday: Saturday and Sunday do not count.
        Habit habit = habit(List.of(new ScheduleEntry(CREATED, ScheduleType.WEEKDAYS, Set.of())), MONDAY.minusDays(3), 4);

        assertThat(habit.currentStreak(MONDAY)).isEqualTo(4);
    }

    @Test
    void usesTheScheduleThatWasValidOnEachDay() {
        List<ScheduleEntry> history = List.of(
                new ScheduleEntry(CREATED, ScheduleType.DAILY, Set.of()),
                new ScheduleEntry(MONDAY, ScheduleType.CUSTOM, Set.of(DayOfWeek.WEDNESDAY)));
        Habit habit = habit(history, null, 0);

        assertThat(habit.appliesOn(MONDAY.minusDays(1))).isTrue();   // Sunday, daily schedule
        assertThat(habit.appliesOn(MONDAY)).isFalse();               // Monday, Wednesdays only
        assertThat(habit.appliesOn(MONDAY.plusDays(2))).isTrue();    // Wednesday
    }

    @Test
    void doesNotApplyBeforeItWasCreated() {
        assertThat(daily(null, 0).appliesOn(CREATED.minusDays(1))).isFalse();
    }

    @Test
    void changingTheScheduleOnlyAffectsTheFuture() {
        Habit habit = daily(null, 0);
        ScheduleEntry weekdays = new ScheduleEntry(MONDAY, ScheduleType.WEEKDAYS, Set.of());

        List<ScheduleEntry> history = habit.scheduleHistoryWith(weekdays);

        assertThat(history).hasSize(2);
        assertThat(history.get(0).type()).isEqualTo(ScheduleType.DAILY);
        assertThat(history.get(1)).isEqualTo(weekdays);
    }

    @Test
    void secondChangeOnTheSameDayReplacesTheFirst() {
        Habit habit = habit(List.of(
                new ScheduleEntry(CREATED, ScheduleType.DAILY, Set.of()),
                new ScheduleEntry(MONDAY, ScheduleType.WEEKDAYS, Set.of())), null, 0);

        List<ScheduleEntry> history = habit.scheduleHistoryWith(
                new ScheduleEntry(MONDAY, ScheduleType.CUSTOM, Set.of(DayOfWeek.MONDAY)));

        assertThat(history).hasSize(2);
        assertThat(history.get(1).type()).isEqualTo(ScheduleType.CUSTOM);
    }

    private static Habit daily(LocalDate lastDoneOn, int streak) {
        return habit(List.of(new ScheduleEntry(CREATED, ScheduleType.DAILY, Set.of())), lastDoneOn, streak);
    }

    private static Habit habit(List<ScheduleEntry> history, LocalDate lastDoneOn, int streak) {
        return new Habit("01HABIT", "Read", "📚", null, HabitStatus.ACTIVE, history, CREATED, lastDoneOn, streak, streak,
                1, Instant.EPOCH);
    }
}
