package com.daybook.days;

import com.daybook.tasks.DayTask;
import com.daybook.worklog.Worklog;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Everything Home and the closing wizard need about one day, in a single response. */
public record DayView(
        LocalDate date,
        DayStatus status,
        Instant closesAt,
        boolean editable,
        Instant editableUntil,
        List<HabitOfDay> habits,
        Worklog worklog,
        List<DayTask> tasks,
        List<DayTask> tomorrowTasks,
        boolean canClose,
        List<MissingToClose> missingToClose,
        List<Warning> warnings) {

    /** {@code done == null} means the habit has not been marked yet. */
    public record HabitOfDay(String habitId, String name, String icon, Boolean done, int currentStreak) {
    }

    /** What is still empty. Informative only: it never prevents closing the day. */
    public enum MissingToClose {
        HABITS, TOMORROW_TASKS
    }

    public enum Warning {
        BELOW_RECOMMENDED_TASKS
    }

    public record PendingDay(LocalDate date, DayStatus status, Instant editableUntil) {
    }
}
