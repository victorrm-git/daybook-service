package com.daybook.days.web;

import com.daybook.days.DayCommandService;
import com.daybook.days.DayView;
import com.daybook.days.DayView.PendingDay;
import com.daybook.days.DayViewService;
import com.daybook.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/days")
class DaysController {

    private final DayViewService dayViews;
    private final DayCommandService dayCommands;

    DaysController(DayViewService dayViews, DayCommandService dayCommands) {
        this.dayViews = dayViews;
        this.dayCommands = dayCommands;
    }

    record HabitEntry(@NotBlank String habitId, @NotNull Boolean done) {
    }

    record MarkHabitsRequest(@NotEmpty @Size(max = 100) List<@Valid HabitEntry> entries) {

        Map<String, Boolean> toMap() {
            Map<String, Boolean> map = new LinkedHashMap<>();
            entries.forEach(entry -> map.put(entry.habitId(), entry.done()));
            return map;
        }
    }

    record ItemsResponse<T>(List<T> items) {
    }

    @GetMapping("/today")
    DayView today(@AuthenticationPrincipal Jwt jwt) {
        return dayViews.today(CurrentUser.from(jwt));
    }

    @GetMapping("/pending")
    ItemsResponse<PendingDay> pending(@AuthenticationPrincipal Jwt jwt) {
        return new ItemsResponse<>(dayViews.pending(CurrentUser.from(jwt)));
    }

    @GetMapping("/{date}")
    DayView day(@AuthenticationPrincipal Jwt jwt,
                @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return dayViews.day(CurrentUser.from(jwt), date);
    }

    @PutMapping("/{date}/habits")
    DayView markHabits(@AuthenticationPrincipal Jwt jwt,
                       @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                       @Valid @RequestBody MarkHabitsRequest request) {
        return dayCommands.markHabits(CurrentUser.from(jwt), date, request.toMap());
    }
}
