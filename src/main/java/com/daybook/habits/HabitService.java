package com.daybook.habits;

import com.daybook.habits.Habit.HabitStatus;
import com.daybook.habits.ScheduleEntry.ScheduleType;
import com.daybook.habits.StreakCalculator.StreakState;
import com.daybook.identity.ProfileService;
import com.daybook.identity.UserProfile;
import com.daybook.shared.error.ApiException;
import com.daybook.shared.security.CurrentUser;
import com.github.f4b6a3.ulid.UlidCreator;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Public API of the habits module: habit management and daily logs. */
@Service
public class HabitService {

    public enum StatusFilter {
        ACTIVE, ARCHIVED, ALL
    }

    private final HabitRepository repository;
    private final ProfileService profiles;
    private final Clock clock;

    HabitService(HabitRepository repository, ProfileService profiles, Clock clock) {
        this.repository = repository;
        this.profiles = profiles;
        this.clock = clock;
    }

    public List<Habit> list(CurrentUser user, StatusFilter filter) {
        return repository.findAll(user.id()).stream()
                .filter(habit -> filter == StatusFilter.ALL || habit.status().name().equals(filter.name()))
                .sorted(Comparator.comparing(Habit::createdAt, Comparator.nullsLast(Comparator.naturalOrder())))
                .toList();
    }

    public Habit get(CurrentUser user, String habitId) {
        return find(user.id(), habitId);
    }

    public LocalDate today(CurrentUser user) {
        UserProfile profile = profiles.getOrProvision(user, null);
        return profiles.today(profile);
    }

    public Habit create(CurrentUser user, HabitCommand command) {
        LocalDate today = today(user);
        String name = normalizeName(command.name());
        ensureNameAvailable(user.id(), name, null);
        Habit habit = new Habit(
                UlidCreator.getMonotonicUlid().toString(),
                name,
                blankToNull(command.icon()),
                blankToNull(command.color()),
                HabitStatus.ACTIVE,
                List.of(schedule(command, today)),
                today,
                null,
                0,
                0,
                1,
                clock.instant());
        repository.insert(user.id(), habit);
        return habit;
    }

    public Habit update(CurrentUser user, String habitId, HabitCommand command, long expectedVersion) {
        Habit current = find(user.id(), habitId);
        checkVersion(current, expectedVersion);
        String name = normalizeName(command.name());
        if (current.status() == HabitStatus.ACTIVE) {
            ensureNameAvailable(user.id(), name, habitId);
        }
        Habit updated = new Habit(
                current.id(),
                name,
                blankToNull(command.icon()),
                blankToNull(command.color()),
                current.status(),
                current.scheduleHistoryWith(schedule(command, today(user))),
                current.createdOn(),
                current.lastDoneOn(),
                current.streakAtLastDone(),
                current.bestStreak(),
                current.version() + 1,
                current.createdAt());
        save(user.id(), updated);
        return updated;
    }

    public Habit archive(CurrentUser user, String habitId) {
        return changeStatus(user, habitId, HabitStatus.ARCHIVED);
    }

    public Habit unarchive(CurrentUser user, String habitId) {
        Habit habit = find(user.id(), habitId);
        if (habit.status() == HabitStatus.ARCHIVED) {
            ensureNameAvailable(user.id(), habit.name(), habitId);
        }
        return changeStatus(user, habitId, HabitStatus.ACTIVE);
    }

    /**
     * Stores the logs of {@code date} and recomputes the streaks of the affected habits.
     * The caller (days module) has already checked that the day is editable.
     */
    public void logHabits(String userId, LocalDate date, Map<String, Boolean> doneByHabitId, LocalDate today) {
        List<Habit> habits = doneByHabitId.keySet().stream().map(id -> find(userId, id)).toList();
        for (Habit habit : habits) {
            if (habit.status() != HabitStatus.ACTIVE || !habit.appliesOn(date)) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "HABIT_NOT_APPLICABLE",
                        "Habit " + habit.id() + " does not apply on " + date);
            }
        }
        repository.saveLogs(userId, date, doneByHabitId, clock.instant());
        for (Habit habit : habits) {
            StreakState streak = StreakCalculator.compute(habit, repository.findLogs(userId, habit.id()), today);
            repository.saveStreak(userId, habit.id(), streak);
        }
    }

    private Habit changeStatus(CurrentUser user, String habitId, HabitStatus status) {
        Habit current = find(user.id(), habitId);
        if (current.status() == status) {
            return current;
        }
        Habit updated = new Habit(current.id(), current.name(), current.icon(), current.color(), status,
                current.scheduleHistory(), current.createdOn(), current.lastDoneOn(), current.streakAtLastDone(),
                current.bestStreak(), current.version() + 1, current.createdAt());
        save(user.id(), updated);
        return updated;
    }

    private void save(String userId, Habit habit) {
        if (!repository.update(userId, habit)) {
            throw ApiException.conflict("CONCURRENT_MODIFICATION", "The habit was modified by another request");
        }
    }

    private Habit find(String userId, String habitId) {
        return repository.findById(userId, habitId)
                .orElseThrow(() -> ApiException.notFound("Habit not found"));
    }

    private void ensureNameAvailable(String userId, String name, String excludedHabitId) {
        String key = name.toLowerCase(Locale.ROOT);
        boolean taken = repository.findAll(userId).stream()
                .filter(habit -> habit.status() == HabitStatus.ACTIVE)
                .filter(habit -> !habit.id().equals(excludedHabitId))
                .anyMatch(habit -> habit.name().toLowerCase(Locale.ROOT).equals(key));
        if (taken) {
            throw ApiException.conflict("HABIT_NAME_TAKEN", "An active habit with this name already exists");
        }
    }

    private static void checkVersion(Habit habit, long expectedVersion) {
        if (habit.version() != expectedVersion) {
            throw ApiException.conflict("CONCURRENT_MODIFICATION", "The habit was modified by another request");
        }
    }

    private static ScheduleEntry schedule(HabitCommand command, LocalDate from) {
        Set<DayOfWeek> days = command.days() == null ? Set.of() : command.days();
        if (command.scheduleType() == ScheduleType.CUSTOM && days.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "A custom schedule needs at least one day");
        }
        return new ScheduleEntry(from, command.scheduleType(),
                command.scheduleType() == ScheduleType.CUSTOM ? days : Set.of());
    }

    private static String normalizeName(String name) {
        return name.trim().replaceAll("\\s+", " ");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
