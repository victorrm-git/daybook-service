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
import com.daybook.shared.error.ApiException;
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
import org.springframework.http.HttpStatus;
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
        return view(profile, profiles.today(profile));
    }

    public DayView day(CurrentUser user, LocalDate date) {
        UserProfile profile = profiles.getOrProvision(user, null);
        if (date.isAfter(profiles.today(profile))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DAY_IN_FUTURE", "The day " + date + " has not started yet");
        }
        return view(profile, date);
    }

    /** Tasks of a day (today, tomorrow or a past day). */
    public List<DayTask> tasks(CurrentUser user, LocalDate date) {
        UserProfile profile = profiles.getOrProvision(user, null);
        if (date.isAfter(profiles.today(profile).plusDays(1))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DAY_IN_FUTURE", "No tasks can exist for " + date);
        }
        return tasks.tasksFor(profile.id(), date);
    }

    /** Worklog entry of a day, with whether it can still be edited. */
    public record WorklogEntry(LocalDate date, String done, String learned, boolean editable) {
    }

    public static final int MAX_WORKLOG_RANGE_DAYS = 366;

    /** Non-empty worklog entries between two dates, newest first. */
    public List<WorklogEntry> worklog(CurrentUser user, LocalDate from, LocalDate to) {
        if (to.isBefore(from) || from.plusDays(MAX_WORKLOG_RANGE_DAYS).isBefore(to)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "The range must be valid and at most " + MAX_WORKLOG_RANGE_DAYS + " days");
        }
        UserProfile profile = profiles.getOrProvision(user, null);
        LocalDate today = profiles.today(profile);
        // Only recent days can still be editable; older ones are read-only without checking.
        LocalDate oldestEditable = today.minusDays(profile.settings().correctionWindowDays() + 1L);
        return worklogs.findBetween(profile.id(), from, to).entrySet().stream()
                .filter(entry -> !entry.getValue().blank())
                .sorted(Map.Entry.<LocalDate, Worklog>comparingByKey().reversed())
                .map(entry -> new WorklogEntry(entry.getKey(), entry.getValue().done(), entry.getValue().learned(),
                        !entry.getKey().isBefore(oldestEditable) && !entry.getKey().isAfter(today)
                                && state(profile, entry.getKey()).editable()))
                .toList();
    }

    /** Current state of a day: stored record (if any) and derived status. */
    public DayState state(UserProfile profile, LocalDate date) {
        UserSettings settings = profile.settings();
        Instant now = clock.instant();
        DayRecord record = days.find(profile.id(), date).orElse(null);
        Instant closesAt = closesAt(record, date, settings);
        DayStatus status = DayStatusResolver.resolve(record, closesAt, now);
        boolean editable = !date.isBefore(profile.createdOn())
                && DayStatusResolver.isEditable(status, closesAt, settings.correctionWindowDays(), now);
        return new DayState(date, status, closesAt,
                LogicalDayCalculator.editableUntil(closesAt, settings.correctionWindowDays()), editable);
    }

    public record DayState(LocalDate date, DayStatus status, Instant closesAt, Instant editableUntil,
                           boolean editable) {
    }

    DayView view(UserProfile profile, LocalDate date) {
        UserSettings settings = profile.settings();
        String userId = profile.id();
        LocalDate today = profiles.today(profile);
        DayState state = state(profile, date);

        List<Habit> habitsOfDay = habits.activeHabits(userId).stream()
                .filter(habit -> habit.appliesOn(date))
                .toList();
        Map<String, Boolean> logs = habits.logsOn(userId, date, habitsOfDay.stream().map(Habit::id).toList());
        List<HabitOfDay> habitViews = habitsOfDay.stream()
                .map(habit -> new HabitOfDay(habit.id(), habit.name(), habit.icon(),
                        logs.get(habit.id()), habit.currentStreak(today)))
                .toList();

        List<DayTask> dayTasks = tasks.tasksFor(userId, date);
        List<DayTask> nextDayTasks = tasks.tasksFor(userId, date.plusDays(1));

        Worklog worklog = settings.worklogEnabled()
                ? worklogs.find(userId, date).filter(entry -> !entry.blank()).orElse(null)
                : null;

        List<MissingToClose> missing = new ArrayList<>();
        if (habitViews.stream().anyMatch(habit -> habit.done() == null)) {
            missing.add(MissingToClose.HABITS);
        }
        if (nextDayTasks.isEmpty()) {
            missing.add(MissingToClose.TOMORROW_TASKS);
        }

        List<Warning> warnings = new ArrayList<>();
        if (date.equals(today) && isPending(profile, today.minusDays(1))) {
            warnings.add(Warning.PREVIOUS_DAY_NOT_CLOSED);
        }
        if (!nextDayTasks.isEmpty() && nextDayTasks.size() < settings.recommendedTasks()) {
            warnings.add(Warning.BELOW_RECOMMENDED_TASKS);
        }

        return new DayView(
                date,
                state.status(),
                state.closesAt(),
                state.editable(),
                state.editableUntil(),
                habitViews,
                worklog,
                dayTasks,
                nextDayTasks,
                state.status() == DayStatus.OPEN && missing.isEmpty(),
                List.copyOf(missing),
                List.copyOf(warnings));
    }

    /** Automatically closed days that are still inside the correction window, oldest first. */
    public List<PendingDay> pending(CurrentUser user) {
        UserProfile profile = profiles.getOrProvision(user, null);
        UserSettings settings = profile.settings();
        Instant now = clock.instant();
        LocalDate today = profiles.today(profile);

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

    boolean isPending(UserProfile profile, LocalDate date) {
        if (date.isBefore(profile.createdOn())) {
            return false;
        }
        DayState state = state(profile, date);
        return DayStatusResolver.isPending(state.status(), state.closesAt(),
                profile.settings().correctionWindowDays(), clock.instant());
    }

    static Instant closesAt(DayRecord record, LocalDate date, UserSettings settings) {
        if (record != null && record.closesAt() != null) {
            return record.closesAt();
        }
        return LogicalDayCalculator.closesAt(date, settings.timezone(), settings.cutoffTime());
    }
}
