package com.daybook.tasks;

import com.daybook.shared.error.ApiException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Public write API of the tasks module. The caller decides which dates can be edited. */
@Service
public class TaskService {

    private final TaskProvider provider;
    private final Clock clock;

    TaskService(TaskProvider provider, Clock clock) {
        this.provider = provider;
        this.clock = clock;
    }

    /**
     * Replaces the tasks of {@code date} with {@code titles} (1 to 3, in priority order).
     * Tasks whose title does not change keep their completed flag.
     *
     * @param definedDuringTheDay true when the tasks are set on the same day (not in the
     *                            previous night's close); new tasks are then marked as late
     */
    public List<DayTask> setTasks(String userId, LocalDate date, List<String> titles, boolean definedDuringTheDay) {
        List<String> cleaned = titles.stream().map(String::strip).filter(title -> !title.isEmpty()).toList();
        if (cleaned.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "At least one task is required");
        }
        if (cleaned.size() > TaskProvider.MAX_TASKS_PER_DAY) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "TASK_LIMIT_EXCEEDED",
                    "A day can have at most " + TaskProvider.MAX_TASKS_PER_DAY + " tasks");
        }
        Map<String, DayTask> existing = provider.tasksFor(userId, date).stream()
                .collect(Collectors.toMap(DayTask::title, Function.identity(), (first, second) -> first));
        boolean hadTasks = !existing.isEmpty();

        List<DayTask> tasks = new ArrayList<>();
        for (int index = 0; index < cleaned.size(); index++) {
            String title = cleaned.get(index);
            DayTask previous = existing.get(title);
            boolean completed = previous != null && previous.completed();
            boolean late = previous != null ? previous.lateDefined() : definedDuringTheDay && !hadTasks;
            tasks.add(new DayTask(index + 1, title, completed, late));
        }
        provider.replaceTasks(userId, date, tasks);
        return List.copyOf(tasks);
    }

    public DayTask setCompleted(String userId, LocalDate date, int position, boolean completed) {
        return provider.setCompleted(userId, date, position, completed, clock.instant())
                .orElseThrow(() -> ApiException.notFound("Task not found"));
    }
}
