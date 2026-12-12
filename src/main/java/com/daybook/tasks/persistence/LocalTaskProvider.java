package com.daybook.tasks.persistence;

import static com.daybook.shared.dynamo.Items.bool;
import static com.daybook.shared.dynamo.Items.key;
import static com.daybook.shared.dynamo.Items.n;
import static com.daybook.shared.dynamo.Items.num;
import static com.daybook.shared.dynamo.Items.s;
import static com.daybook.shared.dynamo.Items.str;
import static com.daybook.shared.dynamo.Items.userPk;

import com.daybook.shared.dynamo.DynamoProperties;
import com.daybook.shared.dynamo.Items;
import com.daybook.tasks.DayTask;
import com.daybook.tasks.TaskProvider;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.ReturnValue;

/** Tasks stored in the table: {@code SK=TASK#{date}#{position}}. */
@Repository
class LocalTaskProvider implements TaskProvider {

    private final DynamoDbClient dynamo;
    private final String table;

    LocalTaskProvider(DynamoDbClient dynamo, DynamoProperties properties) {
        this.dynamo = dynamo;
        this.table = properties.tableName();
    }

    @Override
    public List<DayTask> tasksFor(String userId, LocalDate date) {
        return dynamo.query(builder -> builder
                        .tableName(table)
                        .keyConditionExpression("PK = :pk AND begins_with(SK, :prefix)")
                        .expressionAttributeValues(Map.of(
                                ":pk", s(userPk(userId)),
                                ":prefix", s(prefix(date))))
                        .consistentRead(true))
                .items().stream()
                .map(LocalTaskProvider::fromItem)
                .sorted(Comparator.comparingInt(DayTask::position))
                .limit(MAX_TASKS_PER_DAY)
                .toList();
    }

    @Override
    public void replaceTasks(String userId, LocalDate date, List<DayTask> tasks) {
        for (DayTask task : tasks) {
            Map<String, AttributeValue> item = new HashMap<>(key(userPk(userId), sk(date, task.position())));
            item.put("type", s("TASK"));
            item.put("date", s(date.toString()));
            item.put("position", n(task.position()));
            item.put("title", s(task.title()));
            item.put("completed", Items.bool(task.completed()));
            item.put("lateDefined", Items.bool(task.lateDefined()));
            dynamo.putItem(builder -> builder.tableName(table).item(item));
        }
        for (int position = tasks.size() + 1; position <= MAX_TASKS_PER_DAY; position++) {
            Map<String, AttributeValue> itemKey = key(userPk(userId), sk(date, position));
            dynamo.deleteItem(builder -> builder.tableName(table).key(itemKey));
        }
    }

    @Override
    public Optional<DayTask> setCompleted(String userId, LocalDate date, int position, boolean completed, Instant now) {
        Map<String, AttributeValue> values = new HashMap<>();
        values.put(":completed", Items.bool(completed));
        String expression = "SET completed = :completed";
        if (completed) {
            values.put(":now", s(now.toString()));
            expression += ", completedAt = :now";
        } else {
            expression += " REMOVE completedAt";
        }
        String finalExpression = expression;
        try {
            Map<String, AttributeValue> updated = dynamo.updateItem(builder -> builder
                    .tableName(table)
                    .key(key(userPk(userId), sk(date, position)))
                    .updateExpression(finalExpression)
                    .conditionExpression("attribute_exists(PK)")
                    .expressionAttributeValues(values)
                    .returnValues(ReturnValue.ALL_NEW)).attributes();
            return Optional.of(fromItem(updated));
        } catch (ConditionalCheckFailedException missing) {
            return Optional.empty();
        }
    }

    private static DayTask fromItem(Map<String, AttributeValue> item) {
        return new DayTask(
                (int) num(item, "position", 0),
                str(item, "title"),
                bool(item, "completed", false),
                bool(item, "lateDefined", false));
    }

    private static String prefix(LocalDate date) {
        return "TASK#" + date + "#";
    }

    private static String sk(LocalDate date, int position) {
        return prefix(date) + position;
    }
}
