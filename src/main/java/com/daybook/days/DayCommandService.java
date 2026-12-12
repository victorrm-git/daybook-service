package com.daybook.days;

import com.daybook.days.DayViewService.DayState;
import com.daybook.habits.HabitService;
import com.daybook.identity.ProfileService;
import com.daybook.identity.UserProfile;
import com.daybook.shared.error.ApiException;
import com.daybook.shared.security.CurrentUser;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Changes made to a day: marking habits (and, later, worklog, tasks and closing). */
@Service
public class DayCommandService {

    private final ProfileService profiles;
    private final DayViewService dayViews;
    private final DayRepository days;
    private final HabitService habits;
    private final Clock clock;

    DayCommandService(ProfileService profiles, DayViewService dayViews, DayRepository days,
                      HabitService habits, Clock clock) {
        this.profiles = profiles;
        this.dayViews = dayViews;
        this.days = days;
        this.habits = habits;
        this.clock = clock;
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

        Instant correctedAt = state.status() == DayStatus.CLOSED_AUTO ? clock.instant() : null;
        days.touch(profile.id(), date, state.closesAt(), correctedAt);
        return dayViews.view(profile, date);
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
