package com.daybook.projects.persistence;

import static com.daybook.shared.dynamo.Items.bool;
import static com.daybook.shared.dynamo.Items.date;
import static com.daybook.shared.dynamo.Items.instant;
import static com.daybook.shared.dynamo.Items.key;
import static com.daybook.shared.dynamo.Items.n;
import static com.daybook.shared.dynamo.Items.num;
import static com.daybook.shared.dynamo.Items.s;
import static com.daybook.shared.dynamo.Items.str;
import static com.daybook.shared.dynamo.Items.userPk;

import com.daybook.projects.Project;
import com.daybook.projects.Project.ProjectStatus;
import com.daybook.projects.Project.ProjectTask;
import com.daybook.projects.ProjectComment;
import com.daybook.projects.ProjectsRepository;
import com.daybook.shared.dynamo.DynamoProperties;
import com.daybook.shared.dynamo.Items;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * Project: {@code SK=PROJECT#{id}}, with its tasks embedded as a list.
 * Comment: {@code SK=PROJECT_COMMENT#{projectId}#{commentId}}.
 */
@Repository
class DynamoProjectsRepository implements ProjectsRepository {

    private static final String PROJECT = "PROJECT#";
    private static final String COMMENT = "PROJECT_COMMENT#";

    private final DynamoDbClient dynamo;
    private final String table;

    DynamoProjectsRepository(DynamoDbClient dynamo, DynamoProperties properties) {
        this.dynamo = dynamo;
        this.table = properties.tableName();
    }

    // ---- Projects ------------------------------------------------------------------------------

    @Override
    public List<Project> findProjects(String userId) {
        return query(userId, PROJECT).stream().map(DynamoProjectsRepository::toProject).toList();
    }

    @Override
    public Optional<Project> findProject(String userId, String projectId) {
        Map<String, AttributeValue> item = dynamo.getItem(builder -> builder
                .tableName(table).key(key(userPk(userId), PROJECT + projectId)).consistentRead(true)).item();
        return item == null || item.isEmpty() ? Optional.empty() : Optional.of(toProject(item));
    }

    @Override
    public void create(String userId, Project project) {
        dynamo.putItem(builder -> builder.tableName(table).item(toItem(userId, project)));
    }

    @Override
    public boolean update(String userId, Project project, long expectedVersion) {
        try {
            dynamo.putItem(builder -> builder.tableName(table).item(toItem(userId, project))
                    .conditionExpression("#version = :expected")
                    .expressionAttributeNames(Map.of("#version", "version"))
                    .expressionAttributeValues(Map.of(":expected", n(expectedVersion))));
            return true;
        } catch (ConditionalCheckFailedException conflict) {
            return false;
        }
    }

    @Override
    public void deleteProject(String userId, String projectId) {
        for (Map<String, AttributeValue> comment : query(userId, COMMENT + projectId + "#")) {
            delete(userId, str(comment, Items.SK));
        }
        delete(userId, PROJECT + projectId);
    }

    // ---- Comments ------------------------------------------------------------------------------

    @Override
    public List<ProjectComment> findComments(String userId, String projectId) {
        String prefix = COMMENT + projectId + "#";
        return query(userId, prefix).stream()
                .map(item -> new ProjectComment(str(item, Items.SK).substring(prefix.length()), projectId,
                        str(item, "text"), instant(item, "createdAt")))
                .sorted(Comparator.comparing(ProjectComment::id).reversed())
                .toList();
    }

    @Override
    public Map<String, Long> countComments(String userId) {
        return query(userId, COMMENT).stream()
                .collect(Collectors.groupingBy(item -> str(item, "projectId"), Collectors.counting()));
    }

    @Override
    public void saveComment(String userId, ProjectComment comment) {
        Map<String, AttributeValue> item = new HashMap<>(
                key(userPk(userId), COMMENT + comment.projectId() + "#" + comment.id()));
        item.put("type", s("PROJECT_COMMENT"));
        item.put("projectId", s(comment.projectId()));
        item.put("text", s(comment.text()));
        item.put("createdAt", s(comment.createdAt().toString()));
        dynamo.putItem(builder -> builder.tableName(table).item(item));
    }

    @Override
    public void deleteComment(String userId, String projectId, String commentId) {
        delete(userId, COMMENT + projectId + "#" + commentId);
    }

    // ---- Mapping -------------------------------------------------------------------------------

    private void delete(String userId, String sk) {
        dynamo.deleteItem(builder -> builder.tableName(table).key(key(userPk(userId), sk)));
    }

    private List<Map<String, AttributeValue>> query(String userId, String prefix) {
        QueryRequest request = QueryRequest.builder()
                .tableName(table)
                .keyConditionExpression("PK = :pk AND begins_with(SK, :prefix)")
                .expressionAttributeValues(Map.of(":pk", s(userPk(userId)), ":prefix", s(prefix)))
                .consistentRead(true)
                .build();
        return dynamo.queryPaginator(request).items().stream().toList();
    }

    private static Map<String, AttributeValue> toItem(String userId, Project project) {
        Map<String, AttributeValue> item = new HashMap<>(key(userPk(userId), PROJECT + project.id()));
        item.put("type", s("PROJECT"));
        item.put("title", s(project.title()));
        if (project.description() != null) {
            item.put("description", s(project.description()));
        }
        item.put("status", s(project.status().name()));
        item.put("order", n(project.order()));
        if (project.dueDate() != null) {
            item.put("dueDate", s(project.dueDate().toString()));
        }
        item.put("tasks", AttributeValue.fromL(project.tasks().stream()
                .map(task -> AttributeValue.fromM(Map.of(
                        "id", s(task.id()), "title", s(task.title()), "done", bool(task.done()))))
                .toList()));
        item.put("version", n(project.version()));
        item.put("createdAt", s(project.createdAt().toString()));
        return item;
    }

    private static Project toProject(Map<String, AttributeValue> item) {
        List<ProjectTask> tasks = item.containsKey("tasks")
                ? item.get("tasks").l().stream().map(AttributeValue::m)
                        .map(task -> new ProjectTask(str(task, "id"), str(task, "title"), bool(task, "done", false)))
                        .toList()
                : List.of();
        return new Project(
                str(item, Items.SK).substring(PROJECT.length()),
                str(item, "title"),
                str(item, "description"),
                ProjectStatus.valueOf(str(item, "status")),
                num(item, "order", 0),
                date(item, "dueDate"),
                tasks,
                num(item, "version", 1),
                instant(item, "createdAt"));
    }
}
