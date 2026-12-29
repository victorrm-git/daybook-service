package com.daybook.projects.web;

import com.daybook.projects.Project;
import com.daybook.projects.Project.ProjectStatus;
import com.daybook.projects.Project.ProjectTask;
import com.daybook.projects.ProjectComment;
import com.daybook.projects.ProjectsService;
import com.daybook.projects.ProjectsService.ProjectView;
import com.daybook.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Board of projects, with their tasks and comments. */
@RestController
@RequestMapping("/api/v1/projects")
class ProjectsController {

    private final ProjectsService projects;

    ProjectsController(ProjectsService projects) {
        this.projects = projects;
    }

    // ---- DTOs ----------------------------------------------------------------------------------

    record CreateRequest(
            @NotBlank @Size(max = 100) String title,
            @Size(max = 4000) String description,
            LocalDate dueDate,
            ProjectStatus status) {
    }

    record DetailsRequest(
            @NotBlank @Size(max = 100) String title,
            @Size(max = 4000) String description,
            LocalDate dueDate) {
    }

    record PositionRequest(@NotNull ProjectStatus status, @Min(0) Integer index) {
    }

    record TaskRequest(@NotBlank @Size(max = 200) String title) {
    }

    /** Null fields keep their value; a title, when sent, cannot be blank. */
    record TaskPatch(@Size(max = 200) @Pattern(regexp = "(?s).*\\S.*") String title, Boolean done) {
    }

    record CommentRequest(@NotBlank @Size(max = 2000) String text) {
    }

    record ProjectResponse(String id, String title, String description, ProjectStatus status, LocalDate dueDate,
                           List<ProjectTask> tasks, long commentCount, long version, Instant createdAt) {

        static ProjectResponse from(ProjectView view) {
            Project project = view.project();
            return new ProjectResponse(project.id(), project.title(), project.description(), project.status(),
                    project.dueDate(), project.tasks(), view.commentCount(), project.version(), project.createdAt());
        }
    }

    record CommentResponse(String id, String text, Instant createdAt) {

        static CommentResponse from(ProjectComment comment) {
            return new CommentResponse(comment.id(), comment.text(), comment.createdAt());
        }
    }

    record ItemsResponse<T>(List<T> items) {
    }

    // ---- Projects ------------------------------------------------------------------------------

    @GetMapping
    ItemsResponse<ProjectResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return board(projects.projects(CurrentUser.from(jwt)));
    }

    @PostMapping
    ResponseEntity<ProjectResponse> create(@AuthenticationPrincipal Jwt jwt,
                                           @Valid @RequestBody CreateRequest request) {
        ProjectView created = projects.create(CurrentUser.from(jwt), request.title(), request.description(),
                request.dueDate(), request.status());
        return ResponseEntity.created(URI.create("/api/v1/projects/" + created.project().id()))
                .body(ProjectResponse.from(created));
    }

    @GetMapping("/{projectId}")
    ProjectResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId) {
        return ProjectResponse.from(projects.project(CurrentUser.from(jwt), projectId));
    }

    @PutMapping("/{projectId}")
    ProjectResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId,
                           @Valid @RequestBody DetailsRequest request) {
        return ProjectResponse.from(projects.updateDetails(CurrentUser.from(jwt), projectId, request.title(),
                request.description(), request.dueDate()));
    }

    /** Moves a project and returns the whole board. */
    @PutMapping("/{projectId}/position")
    ItemsResponse<ProjectResponse> move(@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId,
                                        @Valid @RequestBody PositionRequest request) {
        return board(projects.move(CurrentUser.from(jwt), projectId, request.status(), request.index()));
    }

    @DeleteMapping("/{projectId}")
    ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId) {
        projects.delete(CurrentUser.from(jwt), projectId);
        return ResponseEntity.noContent().build();
    }

    // ---- Tasks ---------------------------------------------------------------------------------

    @PostMapping("/{projectId}/tasks")
    ProjectResponse addTask(@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId,
                            @Valid @RequestBody TaskRequest request) {
        return ProjectResponse.from(projects.addTask(CurrentUser.from(jwt), projectId, request.title()));
    }

    @PatchMapping("/{projectId}/tasks/{taskId}")
    ProjectResponse updateTask(@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId,
                               @PathVariable String taskId, @Valid @RequestBody TaskPatch request) {
        return ProjectResponse.from(projects.updateTask(CurrentUser.from(jwt), projectId, taskId, request.title(),
                request.done()));
    }

    @DeleteMapping("/{projectId}/tasks/{taskId}")
    ProjectResponse deleteTask(@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId,
                               @PathVariable String taskId) {
        return ProjectResponse.from(projects.deleteTask(CurrentUser.from(jwt), projectId, taskId));
    }

    // ---- Comments ------------------------------------------------------------------------------

    @GetMapping("/{projectId}/comments")
    ItemsResponse<CommentResponse> comments(@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId) {
        return new ItemsResponse<>(projects.comments(CurrentUser.from(jwt), projectId).stream()
                .map(CommentResponse::from).toList());
    }

    @PostMapping("/{projectId}/comments")
    ResponseEntity<CommentResponse> addComment(@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId,
                                               @Valid @RequestBody CommentRequest request) {
        ProjectComment comment = projects.addComment(CurrentUser.from(jwt), projectId, request.text());
        return ResponseEntity.created(URI.create("/api/v1/projects/" + projectId + "/comments/" + comment.id()))
                .body(CommentResponse.from(comment));
    }

    @DeleteMapping("/{projectId}/comments/{commentId}")
    ResponseEntity<Void> deleteComment(@AuthenticationPrincipal Jwt jwt, @PathVariable String projectId,
                                       @PathVariable String commentId) {
        projects.deleteComment(CurrentUser.from(jwt), projectId, commentId);
        return ResponseEntity.noContent().build();
    }

    private static ItemsResponse<ProjectResponse> board(List<ProjectView> views) {
        return new ItemsResponse<>(views.stream().map(ProjectResponse::from).toList());
    }
}
