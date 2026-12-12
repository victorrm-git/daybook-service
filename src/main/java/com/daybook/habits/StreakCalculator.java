package com.daybook.habits;

import java.time.LocalDate;
import java.util.Map;

/**
 * Recomputes a habit's streak from its logs. Used after marking or correcting a day, so the
 * stored {@code lastDoneOn}, {@code streakAtLastDone} and {@code bestStreak} stay consistent.
 *
 * <p>Rules: only days on which the habit applies count; a past applicable day that is not done
 * (marked as not done or never marked) breaks the streak; today never breaks it because it can
 * still be marked.
 */
public final class StreakCalculator {

    public record StreakState(LocalDate lastDoneOn, int streakAtLastDone, int bestStreak) {
    }

    private StreakCalculator() {
    }

    public static StreakState compute(Habit habit, Map<LocalDate, Boolean> logs, LocalDate today) {
        LocalDate start = habit.createdOn() != null ? habit.createdOn() : earliest(logs, today);
        int streak = 0;
        int best = 0;
        LocalDate lastDoneOn = null;
        int streakAtLastDone = 0;

        for (LocalDate day = start; !day.isAfter(today); day = day.plusDays(1)) {
            if (!habit.appliesOn(day)) {
                continue;
            }
            if (Boolean.TRUE.equals(logs.get(day))) {
                streak++;
                lastDoneOn = day;
                streakAtLastDone = streak;
                best = Math.max(best, streak);
            } else if (day.isBefore(today)) {
                streak = 0;
            }
        }
        return new StreakState(lastDoneOn, streakAtLastDone, best);
    }

    private static LocalDate earliest(Map<LocalDate, Boolean> logs, LocalDate today) {
        return logs.keySet().stream().min(LocalDate::compareTo).orElse(today);
    }
}
