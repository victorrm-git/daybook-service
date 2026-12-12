package com.daybook.habits.web;

import com.daybook.habits.Habit;
import com.daybook.habits.HabitCommand;
import com.daybook.habits.HabitService;
import com.daybook.habits.HabitService.StatusFilter;
import com.daybook.habits.ScheduleEntry;
import com.daybook.habits.ScheduleEntry.ScheduleType;
import com.daybook.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/habits")
class HabitsController {

    private final HabitService habits;

    HabitsController(HabitService habits) {
        this.habits = habits;
    }

    record ScheduleDto(@NotNull ScheduleType type, Set<DayOfWeek> days) {

        static ScheduleDto from(ScheduleEntry entry) {
            if (entry == null) {
                return new ScheduleDto(ScheduleType.DAILY, Set.of());
            }
            return new ScheduleDto(entry.type(), entry.days());
        }
    }

    record HabitRequest(
            @NotBlank @Size(max = 60) String name,
            @Size(max = 16) String icon,
            @Pattern(regexp = "^#[0-9A-Fa-f]{6}$") String color,
            @NotNull @Valid ScheduleDto schedule,
            Long version) {

        HabitCommand toCommand() {
            return new HabitCommand(name, icon, color, schedule.type(), schedule.days());
        }
    }

    record StatsDto(int currentStreak, int bestStreak, LocalDate lastDoneOn) {
    }

    record HabitResponse(
            String id,
            String name,
            String icon,
            String color,
            ScheduleDto schedule,
            String status,
            StatsDto stats,
            long version,
            Instant createdAt) {

        static HabitResponse from(Habit habit, LocalDate today) {
            return new HabitResponse(
                    habit.id(),
                    habit.name(),
                    habit.icon(),
                    habit.color(),
                    ScheduleDto.from(habit.currentSchedule()),
                    habit.status().name(),
                    new StatsDto(habit.currentStreak(today), habit.bestStreak(), habit.lastDoneOn()),
                    habit.version(),
                    habit.createdAt());
        }
    }

    record ItemsResponse<T>(List<T> items) {
    }

    @GetMapping
    ItemsResponse<HabitResponse> list(@AuthenticationPrincipal Jwt jwt,
                                      @RequestParam(defaultValue = "ACTIVE") StatusFilter status) {
        CurrentUser user = CurrentUser.from(jwt);
        LocalDate today = habits.today(user);
        return new ItemsResponse<>(habits.list(user, status).stream()
                .sorted(Comparator.comparing(Habit::name, String.CASE_INSENSITIVE_ORDER))
                .map(habit -> HabitResponse.from(habit, today))
                .toList());
    }

    @PostMapping
    ResponseEntity<HabitResponse> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody HabitRequest request) {
        CurrentUser user = CurrentUser.from(jwt);
        Habit habit = habits.create(user, request.toCommand());
        return ResponseEntity.created(URI.create("/api/v1/habits/" + habit.id()))
                .body(HabitResponse.from(habit, habits.today(user)));
    }

    @GetMapping("/{habitId}")
    HabitResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable String habitId) {
        CurrentUser user = CurrentUser.from(jwt);
        return HabitResponse.from(habits.get(user, habitId), habits.today(user));
    }

    @PutMapping("/{habitId}")
    HabitResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable String habitId,
                         @Valid @RequestBody HabitRequest request) {
        CurrentUser user = CurrentUser.from(jwt);
        long version = request.version() != null ? request.version() : habits.get(user, habitId).version();
        Habit habit = habits.update(user, habitId, request.toCommand(), version);
        return HabitResponse.from(habit, habits.today(user));
    }

    @PostMapping("/{habitId}/archive")
    HabitResponse archive(@AuthenticationPrincipal Jwt jwt, @PathVariable String habitId) {
        CurrentUser user = CurrentUser.from(jwt);
        return HabitResponse.from(habits.archive(user, habitId), habits.today(user));
    }

    @PostMapping("/{habitId}/unarchive")
    HabitResponse unarchive(@AuthenticationPrincipal Jwt jwt, @PathVariable String habitId) {
        CurrentUser user = CurrentUser.from(jwt);
        return HabitResponse.from(habits.unarchive(user, habitId), habits.today(user));
    }
}
