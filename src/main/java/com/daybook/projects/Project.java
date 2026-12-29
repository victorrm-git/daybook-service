package com.daybook.projects;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * A project: one card of the board.
 *
 * @param order position inside its column (ascending, may have gaps)
 */
public record Project(
        String id,
        String title,
        String description,
        ProjectStatus status,
        long order,
        LocalDate dueDate,
        List<ProjectTask> tasks,
        long version,
        Instant createdAt) {

    /** Columns of the board. */
    public enum ProjectStatus {
        TODO, IN_PROGRESS, DONE
    }

    public record ProjectTask(String id, String title, boolean done) {
    }

    public Project {
        tasks = List.copyOf(tasks);
    }

    Project withDetails(String newTitle, String newDescription, LocalDate newDueDate) {
        return new Project(id, newTitle, newDescription, status, order, newDueDate, tasks, version, createdAt);
    }

    Project withPlace(ProjectStatus newStatus, long newOrder) {
        return new Project(id, title, description, newStatus, newOrder, dueDate, tasks, version, createdAt);
    }

    Project withTasks(List<ProjectTask> newTasks) {
        return new Project(id, title, description, status, order, dueDate, newTasks, version, createdAt);
    }

    Project nextVersion() {
        return new Project(id, title, description, status, order, dueDate, tasks, version + 1, createdAt);
    }
}
