package com.daybook.tasks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.daybook.shared.error.ApiException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class TaskServiceTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 12);

    private final InMemoryTaskProvider provider = new InMemoryTaskProvider();
    private final TaskService service =
            new TaskService(provider, Clock.fixed(Instant.parse("2026-12-12T10:00:00Z"), ZoneOffset.UTC));

    @Test
    void tasksPlannedTheNightBeforeAreNotLate() {
        List<DayTask> tasks = service.setTasks("u", DATE, List.of("Review PR", "Write ADR"), false);

        assertThat(tasks).extracting(DayTask::position).containsExactly(1, 2);
        assertThat(tasks).noneMatch(DayTask::lateDefined);
    }

    @Test
    void tasksAddedDuringTheDayWithoutAPlanAreLate() {
        List<DayTask> tasks = service.setTasks("u", DATE, List.of("Review PR"), true);

        assertThat(tasks).allMatch(DayTask::lateDefined);
    }

    @Test
    void keepsCompletedFlagWhenTheTitleDoesNotChange() {
        service.setTasks("u", DATE, List.of("Review PR", "Write ADR"), false);
        service.setCompleted("u", DATE, 1, true);

        List<DayTask> tasks = service.setTasks("u", DATE, List.of("Write ADR", "Review PR"), true);

        assertThat(tasks.get(1).title()).isEqualTo("Review PR");
        assertThat(tasks.get(1).completed()).isTrue();
        assertThat(tasks).noneMatch(DayTask::lateDefined);
    }

    @Test
    void rejectsMoreThanThreeTasks() {
        assertThatThrownBy(() -> service.setTasks("u", DATE, List.of("a", "b", "c", "d"), false))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).code())
                .isEqualTo("TASK_LIMIT_EXCEEDED");
    }

    @Test
    void requiresAtLeastOneTask() {
        assertThatThrownBy(() -> service.setTasks("u", DATE, List.of("  "), false))
                .isInstanceOf(ApiException.class);
    }

    private static final class InMemoryTaskProvider implements TaskProvider {

        private final Map<LocalDate, List<DayTask>> tasks = new HashMap<>();

        @Override
        public List<DayTask> tasksFor(String userId, LocalDate date) {
            return tasks.getOrDefault(date, List.of());
        }

        @Override
        public void replaceTasks(String userId, LocalDate date, List<DayTask> newTasks) {
            tasks.put(date, new ArrayList<>(newTasks));
        }

        @Override
        public Optional<DayTask> setCompleted(String userId, LocalDate date, int position, boolean completed,
                                              Instant now) {
            List<DayTask> dayTasks = tasks.getOrDefault(date, new ArrayList<>());
            for (int index = 0; index < dayTasks.size(); index++) {
                DayTask task = dayTasks.get(index);
                if (task.position() == position) {
                    DayTask updated = new DayTask(position, task.title(), completed, task.lateDefined());
                    dayTasks.set(index, updated);
                    return Optional.of(updated);
                }
            }
            return Optional.empty();
        }
    }
}
