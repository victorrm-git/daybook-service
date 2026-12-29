package com.daybook.projects;

import com.daybook.projects.Project.ProjectStatus;
import com.daybook.projects.Project.ProjectTask;
import com.daybook.shared.error.ApiException;
import com.daybook.shared.security.CurrentUser;
import com.github.f4b6a3.ulid.UlidCreator;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import org.springframework.stereotype.Service;

/** Public API of the projects module: a board of projects with tasks and comments. */
@Service
public class ProjectsService {

    public static final int MAX_TASKS = 100;
    private static final int MAX_ATTEMPTS = 5;

    /** A project with the number of comments it has. */
    public record ProjectView(Project project, long commentCount) {
    }

    private final ProjectsRepository repository;
    private final Clock clock;

    ProjectsService(ProjectsRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    // ---- Projects ------------------------------------------------------------------------------

    /** Every project, by column and then by position. */
    public List<ProjectView> projects(CurrentUser user) {
        Map<String, Long> comments = repository.countComments(user.id());
        return repository.findProjects(user.id()).stream()
                .sorted(Comparator.comparing(Project::status).thenComparing(BY_POSITION))
                .map(project -> new ProjectView(project, comments.getOrDefault(project.id(), 0L)))
                .toList();
    }

    public ProjectView project(CurrentUser user, String projectId) {
        return view(user, find(user, projectId));
    }

    /** Creates a project at the end of a column. */
    public ProjectView create(CurrentUser user, String title, String description, LocalDate dueDate,
                              ProjectStatus status) {
        ProjectStatus column = status == null ? ProjectStatus.TODO : status;
        long order = column(user, column).stream().mapToLong(Project::order).max().orElse(0) + 1;
        Project project = new Project(newId(), normalize(title), blankToNull(description), column, order, dueDate,
                List.of(), 1, clock.instant());
        repository.create(user.id(), project);
        return new ProjectView(project, 0);
    }

    /** Edits title, description and due date. Tasks and position are not touched. */
    public ProjectView updateDetails(CurrentUser user, String projectId, String title, String description,
                                     LocalDate dueDate) {
        return view(user, modify(user, projectId,
                project -> project.withDetails(normalize(title), blankToNull(description), dueDate)));
    }

    /**
     * Moves a project to a column.
     *
     * @param index position in the column, from 0; null or too large means the end
     * @return the whole board after the move
     */
    public List<ProjectView> move(CurrentUser user, String projectId, ProjectStatus status, Integer index) {
        Project moved = find(user, projectId);
        List<Project> column = new ArrayList<>(column(user, status));
        column.removeIf(project -> project.id().equals(projectId));
        column.add(index == null ? column.size() : Math.min(index, column.size()), moved);
        for (int position = 0; position < column.size(); position++) {
            Project project = column.get(position);
            long order = position + 1L;
            if (project.status() != status || project.order() != order) {
                modify(user, project.id(), current -> current.withPlace(status, order));
            }
        }
        return projects(user);
    }

    public void delete(CurrentUser user, String projectId) {
        find(user, projectId);
        repository.deleteProject(user.id(), projectId);
    }

    // ---- Tasks ---------------------------------------------------------------------------------

    public ProjectView addTask(CurrentUser user, String projectId, String title) {
        ProjectTask task = new ProjectTask(newId(), normalize(title), false);
        return view(user, modify(user, projectId, project -> {
            if (project.tasks().size() >= MAX_TASKS) {
                throw ApiException.conflict("TASK_LIMIT_EXCEEDED",
                        "A project can have at most " + MAX_TASKS + " tasks");
            }
            List<ProjectTask> tasks = new ArrayList<>(project.tasks());
            tasks.add(task);
            return project.withTasks(tasks);
        }));
    }

    /** Changes the title and/or the done flag; null keeps the current value. */
    public ProjectView updateTask(CurrentUser user, String projectId, String taskId, String title, Boolean done) {
        return view(user, modify(user, projectId, project -> {
            requireTask(project, taskId);
            return project.withTasks(project.tasks().stream()
                    .map(task -> !task.id().equals(taskId) ? task : new ProjectTask(taskId,
                            title == null ? task.title() : normalize(title),
                            done == null ? task.done() : done))
                    .toList());
        }));
    }

    public ProjectView deleteTask(CurrentUser user, String projectId, String taskId) {
        return view(user, modify(user, projectId, project -> {
            requireTask(project, taskId);
            return project.withTasks(project.tasks().stream().filter(task -> !task.id().equals(taskId)).toList());
        }));
    }

    // ---- Comments ------------------------------------------------------------------------------

    public List<ProjectComment> comments(CurrentUser user, String projectId) {
        find(user, projectId);
        return repository.findComments(user.id(), projectId);
    }

    public ProjectComment addComment(CurrentUser user, String projectId, String text) {
        find(user, projectId);
        ProjectComment comment = new ProjectComment(newId(), projectId, text.strip(), clock.instant());
        repository.saveComment(user.id(), comment);
        return comment;
    }

    public void deleteComment(CurrentUser user, String projectId, String commentId) {
        find(user, projectId);
        repository.deleteComment(user.id(), projectId, commentId);
    }

    // ---- Helpers -------------------------------------------------------------------------------

    private static final Comparator<Project> BY_POSITION =
            Comparator.comparingLong(Project::order).thenComparing(Project::id);

    /**
     * Applies a change on the latest version, retrying if another request got in between, so that
     * ticking several tasks quickly never loses one.
     */
    private Project modify(CurrentUser user, String projectId, UnaryOperator<Project> change) {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            Project current = find(user, projectId);
            Project updated = change.apply(current).nextVersion();
            if (repository.update(user.id(), updated, current.version())) {
                return updated;
            }
        }
        throw ApiException.conflict("CONCURRENT_MODIFICATION", "The project was modified by another request");
    }

    private Project find(CurrentUser user, String projectId) {
        return repository.findProject(user.id(), projectId)
                .orElseThrow(() -> ApiException.notFound("Project not found"));
    }

    private List<Project> column(CurrentUser user, ProjectStatus status) {
        return repository.findProjects(user.id()).stream()
                .filter(project -> project.status() == status)
                .sorted(BY_POSITION)
                .toList();
    }

    private ProjectView view(CurrentUser user, Project project) {
        return new ProjectView(project, repository.findComments(user.id(), project.id()).size());
    }

    private static void requireTask(Project project, String taskId) {
        if (project.tasks().stream().noneMatch(task -> task.id().equals(taskId))) {
            throw ApiException.notFound("Task not found");
        }
    }

    private static String newId() {
        return UlidCreator.getMonotonicUlid().toString();
    }

    private static String normalize(String value) {
        return value.strip().replaceAll("\\s+", " ");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
