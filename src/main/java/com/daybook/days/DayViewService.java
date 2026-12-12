package com.daybook.days;

import com.daybook.days.DayView.HabitOfDay;
import com.daybook.days.DayView.MissingToClose;
import com.daybook.days.DayView.PendingDay;
import com.daybook.days.DayView.Warning;
import com.daybook.habits.Habit;
import com.daybook.habits.HabitQueries;
import com.daybook.identity.ProfileService;
import com.daybook.identity.UserProfile;
import com.daybook.identity.UserSettings;
import com.daybook.shared.security.CurrentUser;
import com.daybook.shared.time.LogicalDayCalculator;
import com.daybook.tasks.DayTask;
import com.daybook.tasks.TaskProvider;
import com.daybook.worklog.Worklog;
import com.daybook.worklog.WorklogQueries;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Builds the view of a day by composing the habits, tasks and worklog modules. */
@Service
public class DayViewService {

    private final ProfileService profiles;
    private final DayRepository days;
    private final HabitQueries habits;
    private final TaskProvider tasks;
    private final WorklogQueries worklogs;
    private final Clock clock;

    DayViewService(ProfileService profiles, DayRepository days, HabitQueries habits,
                   TaskProvider tasks, WorklogQueries worklogs, Clock clock) {
        this.profiles = profiles;
        this.days = days;
        this.habits = habits;
        this.tasks = tasks;
        this.worklogs = worklogs;
        this.clock = clock;
    }

    public DayView today(CurrentUser user) {
        UserProfile profile = profiles.getOrProvision(user, null);
        UserSettings settings = profile.settings();
        Instant now = clock.instant();
        LocalDate today = LogicalDayCalculator.logicalDate(now, settings.timezone(), settings.cutoffTime());
        String userId = profile.id();

        DayRecord record = days.find(userId, today).orElse(null);
        Instant closesAt = closesAt(record, today, settings);
        DayStatus status = DayStatusResolver.resolve(record, closesAt, now);
        Instant editableUntil = LogicalDayCalculator.editableUntil(closesAt, settings.correctionWindowDays());

        List<Habit> habitsToday = habits.activeHabits(userId).stream()
                .filter(habit -> habit.appliesOn(today))
                .toList();
        Map<String, Boolean> logs = habits.logsOn(userId, today, habitsToday.stream().map(Habit::id).toList());
        List<HabitOfDay> habitViews = habitsToday.stream()
                .map(habit -> new HabitOfDay(habit.id(), habit.name(), habit.icon(),
                        logs.get(habit.id()), habit.currentStreak(today)))
                .toList();

        List<DayTask> todayTasks = tasks.tasksFor(userId, today);
        List<DayTask> tomorrowTasks = tasks.tasksFor(userId, today.plusDays(1));

        Worklog worklog = settings.worklogEnabled()
                ? worklogs.find(userId, today).filter(entry -> !entry.blank()).orElse(null)
                : null;

        List<MissingToClose> missing = new ArrayList<>();
        if (habitViews.stream().anyMatch(habit -> habit.done() == null)) {
            missing.add(MissingToClose.HABITS);
        }
        if (tomorrowTasks.isEmpty()) {
            missing.add(MissingToClose.TOMORROW_TASKS);
        }

        List<Warning> warnings = new ArrayList<>();
        if (isPreviousDayPending(profile, today, now)) {
            warnings.add(Warning.PREVIOUS_DAY_NOT_CLOSED);
        }
        if (!tomorrowTasks.isEmpty() && tomorrowTasks.size() < settings.recommendedTasks()) {
            warnings.add(Warning.BELOW_RECOMMENDED_TASKS);
        }

        return new DayView(
                today,
                status,
                closesAt,
                DayStatusResolver.isEditable(status, closesAt, settings.correctionWindowDays(), now),
                editableUntil,
                habitViews,
                worklog,
                todayTasks,
                tomorrowTasks,
                status == DayStatus.OPEN && missing.isEmpty(),
                List.copyOf(missing),
                List.copyOf(warnings));
    }

    /** Automatically closed days that are still inside the correction window, oldest first. */
    public List<PendingDay> pending(CurrentUser user) {
        UserProfile profile = profiles.getOrProvision(user, null);
        UserSettings settings = profile.settings();
        Instant now = clock.instant();
        LocalDate today = LogicalDayCalculator.logicalDate(now, settings.timezone(), settings.cutoffTime());

        LocalDate from = today.minusDays(settings.correctionWindowDays() + 1L);
        if (from.isBefore(profile.createdOn())) {
            from = profile.createdOn();
        }
        LocalDate to = today.minusDays(1);
        Map<LocalDate, DayRecord> stored = days.findBetween(profile.id(), from, to);

        List<PendingDay> pending = new ArrayList<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            DayRecord record = stored.get(date);
            Instant closesAt = closesAt(record, date, settings);
            DayStatus status = DayStatusResolver.resolve(record, closesAt, now);
            if (DayStatusResolver.isPending(status, closesAt, settings.correctionWindowDays(), now)) {
                pending.add(new PendingDay(date,
                        LogicalDayCalculator.editableUntil(closesAt, settings.correctionWindowDays())));
            }
        }
        return pending;
    }

    private boolean isPreviousDayPending(UserProfile profile, LocalDate today, Instant now) {
        LocalDate yesterday = today.minusDays(1);
        if (yesterday.isBefore(profile.createdOn())) {
            return false;
        }
        UserSettings settings = profile.settings();
        DayRecord record = days.find(profile.id(), yesterday).orElse(null);
        Instant closesAt = closesAt(record, yesterday, settings);
        DayStatus status = DayStatusResolver.resolve(record, closesAt, now);
        return DayStatusResolver.isPending(status, closesAt, settings.correctionWindowDays(), now);
    }

    private static Instant closesAt(DayRecord record, LocalDate date, UserSettings settings) {
        if (record != null && record.closesAt() != null) {
            return record.closesAt();
        }
        return LogicalDayCalculator.closesAt(date, settings.timezone(), settings.cutoffTime());
    }
}
