package com.daybook.habits;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * A habit and the data needed to compute its streak without reading its whole history.
 *
 * @param lastDoneOn       last day the habit was marked as done
 * @param streakAtLastDone streak length on {@code lastDoneOn}
 */
public record Habit(
        String id,
        String name,
        String icon,
        String color,
        HabitStatus status,
        List<ScheduleEntry> scheduleHistory,
        LocalDate createdOn,
        LocalDate lastDoneOn,
        int streakAtLastDone,
        int bestStreak,
        long version,
        Instant createdAt) {

    public enum HabitStatus {
        ACTIVE, ARCHIVED
    }

    /** Gaps longer than this break the streak without checking day by day. */
    private static final long MAX_GAP_DAYS = 366;

    public Habit {
        scheduleHistory = scheduleHistory == null
                ? List.of()
                : scheduleHistory.stream().sorted(Comparator.comparing(ScheduleEntry::from)).toList();
    }

    /** Schedule in force now (the latest entry). */
    public ScheduleEntry currentSchedule() {
        return scheduleHistory.isEmpty() ? null : scheduleHistory.get(scheduleHistory.size() - 1);
    }

    /**
     * Returns the schedule history with {@code schedule} applied from {@code today}. Past days keep
     * the schedule they had; a second change on the same day replaces the first one.
     */
    public List<ScheduleEntry> scheduleHistoryWith(ScheduleEntry schedule) {
        ScheduleEntry current = currentSchedule();
        if (current != null && current.type() == schedule.type() && current.days().equals(schedule.days())) {
            return scheduleHistory;
        }
        List<ScheduleEntry> history = new ArrayList<>(scheduleHistory);
        history.removeIf(entry -> !entry.from().isBefore(schedule.from()));
        history.add(schedule);
        return List.copyOf(history);
    }

    public Habit withStreak(StreakCalculator.StreakState streak) {
        return new Habit(id, name, icon, color, status, scheduleHistory, createdOn, streak.lastDoneOn(),
                streak.streakAtLastDone(), streak.bestStreak(), version, createdAt);
    }

    /** Whether the habit had to be done on {@code date}, according to the schedule valid that day. */
    public boolean appliesOn(LocalDate date) {
        if (createdOn != null && date.isBefore(createdOn)) {
            return false;
        }
        ScheduleEntry current = null;
        for (ScheduleEntry entry : scheduleHistory) {
            if (!entry.from().isAfter(date)) {
                current = entry;
            }
        }
        return current != null && current.appliesOn(date.getDayOfWeek());
    }

    /**
     * Current streak as seen on {@code today}. The streak is broken if any applicable day
     * between {@code lastDoneOn} and today (today excluded, it can still be marked) was missed.
     */
    public int currentStreak(LocalDate today) {
        if (lastDoneOn == null || streakAtLastDone <= 0) {
            return 0;
        }
        if (ChronoUnit.DAYS.between(lastDoneOn, today) > MAX_GAP_DAYS) {
            return 0;
        }
        for (LocalDate day = lastDoneOn.plusDays(1); day.isBefore(today); day = day.plusDays(1)) {
            if (appliesOn(day)) {
                return 0;
            }
        }
        return streakAtLastDone;
    }
}
