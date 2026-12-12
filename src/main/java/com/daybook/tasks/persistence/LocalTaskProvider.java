package com.daybook.tasks.persistence;

import static com.daybook.shared.dynamo.Items.bool;
import static com.daybook.shared.dynamo.Items.num;
import static com.daybook.shared.dynamo.Items.s;
import static com.daybook.shared.dynamo.Items.str;
import static com.daybook.shared.dynamo.Items.userPk;

import com.daybook.shared.dynamo.DynamoProperties;
import com.daybook.tasks.DayTask;
import com.daybook.tasks.TaskProvider;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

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
                                ":prefix", s("TASK#" + date + "#"))))
                .items().stream()
                .map(item -> new DayTask(
                        (int) num(item, "position", 0),
                        str(item, "title"),
                        bool(item, "completed", false),
                        bool(item, "lateDefined", false)))
                .sorted(Comparator.comparingInt(DayTask::position))
                .limit(MAX_TASKS_PER_DAY)
                .toList();
    }
}
