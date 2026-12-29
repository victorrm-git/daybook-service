package com.daybook.projects;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Output port for projects and their comments. */
public interface ProjectsRepository {

    List<Project> findProjects(String userId);

    Optional<Project> findProject(String userId, String projectId);

    void create(String userId, Project project);

    /**
     * Replaces a project only if the stored version is {@code expectedVersion}.
     *
     * @return false if it was modified or deleted in the meantime
     */
    boolean update(String userId, Project project, long expectedVersion);

    /** Deletes the project and all its comments. */
    void deleteProject(String userId, String projectId);

    /** Comments of a project, newest first. */
    List<ProjectComment> findComments(String userId, String projectId);

    /** Number of comments by project id; projects without comments are absent. */
    Map<String, Long> countComments(String userId);

    void saveComment(String userId, ProjectComment comment);

    void deleteComment(String userId, String projectId, String commentId);
}
