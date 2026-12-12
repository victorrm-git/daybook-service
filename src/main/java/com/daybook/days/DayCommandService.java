package com.daybook.days;

import com.daybook.days.DayView.HabitOfDay;
import com.daybook.days.DayView.MissingToClose;
import com.daybook.days.DayView.Warning;
import com.daybook.days.DayViewService.DayState;
import com.daybook.habits.HabitService;
import com.daybook.identity.ProfileService;
import com.daybook.identity.UserProfile;
import com.daybook.shared.error.ApiException;
import com.daybook.shared.security.CurrentUser;
import com.daybook.tasks.DayTask;
import com.daybook.tasks.TaskService;
import com.daybook.worklog.WorklogService;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Changes made to a day: habits, worklog, tasks and the manual close. */
@Service
public class DayCommandService {

    private final ProfileService profiles;
    private final DayViewService dayViews;
    private final DayRepository days;
    private final HabitService habits;
    private final WorklogService worklogs;
    private final TaskService tasks;
    private final Clock clock;

    DayCommandService(ProfileService profiles, DayViewService dayViews, DayRepository days, HabitService habits,
                      WorklogService worklogs, TaskService tasks, Clock clock) {
        this.profiles = profiles;
        this.dayViews = dayViews;
        this.days = days;
        this.habits = habits;
        this.worklogs = worklogs;
        this.tasks = tasks;
        this.clock = clock;
    }

    public record TasksResult(LocalDate date, List<DayTask> items, List<Warning> warnings) {
    }

    /**
     * Marks habits as done / not done on {@code date}. Allowed on the current day and on closed
     * days inside the correction window; an automatically closed day becomes {@code CORRECTED}.
     */
    public DayView markHabits(CurrentUser user, LocalDate date, Map<String, Boolean> doneByHabitId) {
        UserProfile profile = profiles.getOrProvision(user, null);
        LocalDate today = profiles.today(profile);
        DayState state = editableState(profile, date, today);

        habits.logHabits(profile.id(), date, doneByHabitId, today);

        touch(profile, state);
        return dayViews.view(profile, date);
    }

    /** Saves the "done & learned" entry of an editable day. */
    public DayView saveWorklog(CurrentUser user, LocalDate date, String done, String learned) {
        UserProfile profile = profiles.getOrProvision(user, null);
        if (!profile.settings().worklogEnabled()) {
            throw ApiException.conflict("WORKLOG_DISABLED", "Done & learned is disabled in the settings");
        }
        DayState state = editableState(profile, date, profiles.today(profile));
        worklogs.save(profile.id(), date, done, learned);
        touch(profile, state);
        return dayViews.view(profile, date);
    }

    /**
     * Sets the tasks of today or tomorrow. Tomorrow's tasks are the ones planned in the close;
     * today's tasks can be added during the day if they were not planned (they are marked late).
     */
    public TasksResult setTasks(CurrentUser user, LocalDate date, List<String> titles) {
        UserProfile profile = profiles.getOrProvision(user, null);
        LocalDate today = profiles.today(profile);
        if (!date.equals(today) && !date.equals(today.plusDays(1))) {
            throw ApiException.conflict("TASKS_NOT_EDITABLE", "Only today's and tomorrow's tasks can be set");
        }
        boolean duringTheDay = date.equals(today);
        List<DayTask> saved = tasks.setTasks(profile.id(), date, titles, duringTheDay);

        List<Warning> warnings = new ArrayList<>();
        if (duringTheDay && saved.stream().anyMatch(DayTask::lateDefined)
                && dayViews.isPending(profile, today.minusDays(1))) {
            warnings.add(Warning.PREVIOUS_DAY_NOT_CLOSED);
        }
        if (saved.size() < profile.settings().recommendedTasks()) {
            warnings.add(Warning.BELOW_RECOMMENDED_TASKS);
        }
        return new TasksResult(date, saved, List.copyOf(warnings));
    }

    public DayTask completeTask(CurrentUser user, LocalDate date, int position, boolean completed) {
        UserProfile profile = profiles.getOrProvision(user, null);
        editableState(profile, date, profiles.today(profile));
        return tasks.setCompleted(profile.id(), date, position, completed);
    }

    /**
     * Manual close of the current day. Requires every applicable habit to be marked and at
     * least one task for the next day.
     */
    public DayView close(CurrentUser user, LocalDate date) {
        UserProfile profile = profiles.getOrProvision(user, null);
        LocalDate today = profiles.today(profile);
        DayState state = dayViews.state(profile, date);
        if (!date.equals(today) || state.status() != DayStatus.OPEN) {
            throw ApiException.conflict("DAY_NOT_OPEN", "Only the current open day can be closed manually");
        }

        DayView view = dayViews.view(profile, date);
        if (!view.missingToClose().isEmpty()) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("missing", view.missingToClose().stream().map(MissingToClose::name).toList());
            details.put("unmarkedHabitIds", view.habits().stream()
                    .filter(habit -> habit.done() == null)
                    .map(HabitOfDay::habitId)
                    .toList());
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "CLOSE_INCOMPLETE",
                    "Some data is missing to close the day", details);
        }

        if (!days.closeManually(profile.id(), date, state.closesAt(), clock.instant())) {
            throw ApiException.conflict("DAY_NOT_OPEN", "The day is already closed");
        }
        return dayViews.view(profile, date);
    }

    private void touch(UserProfile profile, DayState state) {
        Instant correctedAt = state.status() == DayStatus.CLOSED_AUTO ? clock.instant() : null;
        days.touch(profile.id(), state.date(), state.closesAt(), correctedAt);
    }

    private DayState editableState(UserProfile profile, LocalDate date, LocalDate today) {
        if (date.isAfter(today)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DAY_IN_FUTURE", "The day " + date + " has not started yet");
        }
        DayState state = dayViews.state(profile, date);
        if (!state.editable()) {
            throw ApiException.conflict("DAY_LOCKED", "The day " + date + " can no longer be edited");
        }
        return state;
    }
}
