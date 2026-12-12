package com.daybook.days.persistence;

import static com.daybook.shared.dynamo.Items.instant;
import static com.daybook.shared.dynamo.Items.key;
import static com.daybook.shared.dynamo.Items.n;
import static com.daybook.shared.dynamo.Items.num;
import static com.daybook.shared.dynamo.Items.s;
import static com.daybook.shared.dynamo.Items.str;
import static com.daybook.shared.dynamo.Items.userPk;

import com.daybook.days.DayRecord;
import com.daybook.days.DayRepository;
import com.daybook.shared.dynamo.DynamoProperties;
import com.daybook.shared.dynamo.Items;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

/** Day: {@code SK=DAY#{date}}. */
@Repository
class DynamoDayRepository implements DayRepository {

    private static final String PREFIX = "DAY#";

    private final DynamoDbClient dynamo;
    private final String table;

    DynamoDayRepository(DynamoDbClient dynamo, DynamoProperties properties) {
        this.dynamo = dynamo;
        this.table = properties.tableName();
    }

    @Override
    public Optional<DayRecord> find(String userId, LocalDate date) {
        Map<String, AttributeValue> item = dynamo.getItem(builder -> builder
                .tableName(table)
                .key(key(userPk(userId), PREFIX + date))
                .consistentRead(true)).item();
        return item == null || item.isEmpty() ? Optional.empty() : Optional.of(fromItem(item));
    }

    @Override
    public Map<LocalDate, DayRecord> findBetween(String userId, LocalDate from, LocalDate to) {
        Map<LocalDate, DayRecord> result = new HashMap<>();
        if (to.isBefore(from)) {
            return result;
        }
        dynamo.query(builder -> builder
                        .tableName(table)
                        .keyConditionExpression("PK = :pk AND SK BETWEEN :from AND :to")
                        .expressionAttributeValues(Map.of(
                                ":pk", s(userPk(userId)),
                                ":from", s(PREFIX + from),
                                ":to", s(PREFIX + to))))
                .items()
                .forEach(item -> {
                    DayRecord record = fromItem(item);
                    result.put(record.date(), record);
                });
        return result;
    }

    @Override
    public void touch(String userId, LocalDate date, Instant closesAt, Instant correctedAt) {
        Map<String, AttributeValue> values = new HashMap<>();
        values.put(":closesAt", s(closesAt.toString()));
        values.put(":zero", n(0));
        values.put(":one", n(1));
        values.put(":type", s("DAY"));
        String expression = "SET closesAt = if_not_exists(closesAt, :closesAt), #type = :type, "
                + "version = if_not_exists(version, :zero) + :one";
        if (correctedAt != null) {
            values.put(":correctedAt", s(correctedAt.toString()));
            expression += ", correctedAt = if_not_exists(correctedAt, :correctedAt)";
        }
        String finalExpression = expression;
        dynamo.updateItem(builder -> builder
                .tableName(table)
                .key(key(userPk(userId), PREFIX + date))
                .updateExpression(finalExpression)
                .expressionAttributeNames(Map.of("#type", "type"))
                .expressionAttributeValues(values));
    }

    @Override
    public boolean closeManually(String userId, LocalDate date, Instant closesAt, Instant closedAt) {
        if (!closedAt.isBefore(closesAt)) {
            return false;
        }
        Map<String, AttributeValue> values = new HashMap<>();
        values.put(":closesAt", s(closesAt.toString()));
        values.put(":closedAt", s(closedAt.toString()));
        values.put(":zero", n(0));
        values.put(":one", n(1));
        values.put(":type", s("DAY"));
        try {
            dynamo.updateItem(builder -> builder
                    .tableName(table)
                    .key(key(userPk(userId), PREFIX + date))
                    .updateExpression("SET closesAt = if_not_exists(closesAt, :closesAt), #type = :type, "
                            + "closedManuallyAt = :closedAt, version = if_not_exists(version, :zero) + :one")
                    .conditionExpression("attribute_not_exists(closedManuallyAt)")
                    .expressionAttributeNames(Map.of("#type", "type"))
                    .expressionAttributeValues(values));
            return true;
        } catch (ConditionalCheckFailedException alreadyClosed) {
            return false;
        }
    }

    private static DayRecord fromItem(Map<String, AttributeValue> item) {
        return new DayRecord(
                LocalDate.parse(str(item, Items.SK).substring(PREFIX.length())),
                instant(item, "closesAt"),
                instant(item, "closedManuallyAt"),
                instant(item, "correctedAt"),
                num(item, "version", 1));
    }
}
