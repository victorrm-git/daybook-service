package com.daybook.projects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.daybook.projects.Project.ProjectStatus;
import com.daybook.projects.Project.ProjectTask;
import com.daybook.projects.ProjectsService.ProjectView;
import com.daybook.shared.error.ApiException;
import com.daybook.shared.security.CurrentUser;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class ProjectsServiceTest {

    private static final CurrentUser USER = new CurrentUser("u", "u@example.com", "U", "U", "user");

    private final InMemoryRepository repository = new InMemoryRepository();
    private final ProjectsService service =
            new ProjectsService(repository, Clock.fixed(Instant.parse("2026-12-12T10:00:00Z"), ZoneOffset.UTC));

    @Test
    void newProjectsGoToTheEndOfTheirColumn() {
        create("A");
        create("B");

        assertThat(titles(ProjectStatus.TODO)).containsExactly("A", "B");
    }

    @Test
    void movesInsideAColumn() {
        create("A");
        create("B");
        String c = create("C");

        service.move(USER, c, ProjectStatus.TODO, 0);

        assertThat(titles(ProjectStatus.TODO)).containsExactly("C", "A", "B");
    }

    @Test
    void movesToAPositionOfAnotherColumn() {
        String a = create("A");
        String b = create("B");
        String c = create("C");
        service.move(USER, a, ProjectStatus.DONE, null);
        service.move(USER, b, ProjectStatus.DONE, null);

        service.move(USER, c, ProjectStatus.DONE, 1);

        assertThat(titles(ProjectStatus.TODO)).isEmpty();
        assertThat(titles(ProjectStatus.DONE)).containsExactly("A", "C", "B");
    }

    @Test
    void editingDetailsKeepsTasksAndColumn() {
        String id = create("A");
        service.addTask(USER, id, "Task");
        service.move(USER, id, ProjectStatus.IN_PROGRESS, null);

        Project updated = service.updateDetails(USER, id, " New  title ", " ", LocalDate.of(2027, 1, 15)).project();

        assertThat(updated.title()).isEqualTo("New title");
        assertThat(updated.description()).isNull();
        assertThat(updated.dueDate()).isEqualTo("2027-01-15");
        assertThat(updated.status()).isEqualTo(ProjectStatus.IN_PROGRESS);
        assertThat(updated.tasks()).hasSize(1);
    }

    @Test
    void addsCompletesRenamesAndDeletesTasks() {
        String id = create("A");
        service.addTask(USER, id, "One");
        List<ProjectTask> tasks = service.addTask(USER, id, "Two").project().tasks();

        service.updateTask(USER, id, tasks.get(0).id(), null, true);
        service.updateTask(USER, id, tasks.get(0).id(), "Uno", null);
        Project updated = service.deleteTask(USER, id, tasks.get(1).id()).project();

        assertThat(updated.tasks()).containsExactly(new ProjectTask(tasks.get(0).id(), "Uno", true));
    }

    @Test
    void retriesOnTopOfAConcurrentChangeWithoutLosingIt() {
        String id = create("A");
        repository.beforeNextUpdate = () -> service.addTask(USER, id, "From another tab");

        Project updated = service.addTask(USER, id, "Mine").project();

        assertThat(updated.tasks()).extracting(ProjectTask::title).containsExactly("From another tab", "Mine");
    }

    @Test
    void countsCommentsAndDeletesThemWithTheProject() {
        String id = create("A");
        service.addComment(USER, id, "First");
        service.addComment(USER, id, "Second");

        assertThat(service.comments(USER, id)).extracting(ProjectComment::text).containsExactly("Second", "First");
        assertThat(service.projects(USER)).extracting(ProjectView::commentCount).containsExactly(2L);

        service.delete(USER, id);

        assertThat(service.projects(USER)).isEmpty();
        assertThat(repository.comments).isEmpty();
    }

    @Test
    void unknownProjectsAndTasksAreNotFound() {
        String id = create("A");

        assertThatThrownBy(() -> service.addComment(USER, "nope", "x")).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.updateTask(USER, id, "nope", null, true)).isInstanceOf(ApiException.class);
    }

    @Test
    void limitsTheNumberOfTasks() {
        String id = create("A");
        for (int i = 0; i < ProjectsService.MAX_TASKS; i++) {
            service.addTask(USER, id, "Task " + i);
        }

        assertThatThrownBy(() -> service.addTask(USER, id, "One more"))
                .isInstanceOf(ApiException.class)
                .extracting(error -> ((ApiException) error).code())
                .isEqualTo("TASK_LIMIT_EXCEEDED");
    }

    private String create(String title) {
        return service.create(USER, title, null, null, null).project().id();
    }

    private List<String> titles(ProjectStatus status) {
        return service.projects(USER).stream().map(ProjectView::project)
                .filter(project -> project.status() == status).map(Project::title).toList();
    }

    private static final class InMemoryRepository implements ProjectsRepository {

        private final Map<String, Project> projects = new LinkedHashMap<>();
        private final List<ProjectComment> comments = new ArrayList<>();
        private Runnable beforeNextUpdate;

        @Override
        public List<Project> findProjects(String userId) {
            return List.copyOf(projects.values());
        }

        @Override
        public Optional<Project> findProject(String userId, String projectId) {
            return Optional.ofNullable(projects.get(projectId));
        }

        @Override
        public void create(String userId, Project project) {
            projects.put(project.id(), project);
        }

        @Override
        public boolean update(String userId, Project project, long expectedVersion) {
            if (beforeNextUpdate != null) {
                Runnable concurrent = beforeNextUpdate;
                beforeNextUpdate = null;
                concurrent.run();
            }
            Project stored = projects.get(project.id());
            if (stored == null || stored.version() != expectedVersion) {
                return false;
            }
            projects.put(project.id(), project);
            return true;
        }

        @Override
        public void deleteProject(String userId, String projectId) {
            projects.remove(projectId);
            comments.removeIf(comment -> comment.projectId().equals(projectId));
        }

        @Override
        public List<ProjectComment> findComments(String userId, String projectId) {
            return comments.stream().filter(comment -> comment.projectId().equals(projectId))
                    .sorted(Comparator.comparing(ProjectComment::id).reversed()).toList();
        }

        @Override
        public Map<String, Long> countComments(String userId) {
            return comments.stream()
                    .collect(Collectors.groupingBy(ProjectComment::projectId, Collectors.counting()));
        }

        @Override
        public void saveComment(String userId, ProjectComment comment) {
            comments.add(comment);
        }

        @Override
        public void deleteComment(String userId, String projectId, String commentId) {
            comments.removeIf(comment -> comment.id().equals(commentId));
        }
    }
}
