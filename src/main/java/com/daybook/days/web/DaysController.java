package com.daybook.days.web;

import com.daybook.days.DayCommandService;
import com.daybook.days.DayCommandService.TasksResult;
import com.daybook.days.DayView;
import com.daybook.days.DayView.PendingDay;
import com.daybook.days.DayViewService;
import com.daybook.shared.security.CurrentUser;
import com.daybook.tasks.DayTask;
import com.daybook.worklog.WorklogService;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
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

    record WorklogRequest(@Size(max = WorklogService.MAX_LENGTH) String done,
                          @Size(max = WorklogService.MAX_LENGTH) String learned) {
    }

    record TaskTitle(@NotBlank @Size(max = 120) String title) {
    }

    record SetTasksRequest(@NotEmpty @Size(max = 10) List<@Valid TaskTitle> tasks) {

        List<String> titles() {
            return tasks.stream().map(TaskTitle::title).toList();
        }
    }

    record CompleteTaskRequest(@NotNull Boolean completed) {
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

    @PutMapping("/{date}/worklog")
    DayView saveWorklog(@AuthenticationPrincipal Jwt jwt,
                        @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                        @Valid @RequestBody WorklogRequest request) {
        return dayCommands.saveWorklog(CurrentUser.from(jwt), date, request.done(), request.learned());
    }

    @GetMapping("/{date}/tasks")
    ItemsResponse<DayTask> tasks(@AuthenticationPrincipal Jwt jwt,
                                 @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return new ItemsResponse<>(dayViews.tasks(CurrentUser.from(jwt), date));
    }

    @PutMapping("/{date}/tasks")
    TasksResult setTasks(@AuthenticationPrincipal Jwt jwt,
                         @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                         @Valid @RequestBody SetTasksRequest request) {
        return dayCommands.setTasks(CurrentUser.from(jwt), date, request.titles());
    }

    @PatchMapping("/{date}/tasks/{position}")
    DayTask completeTask(@AuthenticationPrincipal Jwt jwt,
                         @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                         @PathVariable int position,
                         @Valid @RequestBody CompleteTaskRequest request) {
        return dayCommands.completeTask(CurrentUser.from(jwt), date, position, request.completed());
    }

    @PostMapping("/{date}/close")
    DayView close(@AuthenticationPrincipal Jwt jwt,
                  @PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return dayCommands.close(CurrentUser.from(jwt), date);
    }
}
