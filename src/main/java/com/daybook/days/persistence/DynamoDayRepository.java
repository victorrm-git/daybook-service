package com.daybook.days.persistence;

import static com.daybook.shared.dynamo.Items.instant;
import static com.daybook.shared.dynamo.Items.key;
import static com.daybook.shared.dynamo.Items.num;
import static com.daybook.shared.dynamo.Items.s;
import static com.daybook.shared.dynamo.Items.str;
import static com.daybook.shared.dynamo.Items.userPk;

import com.daybook.days.DayRecord;
import com.daybook.days.DayRepository;
import com.daybook.shared.dynamo.DynamoProperties;
import com.daybook.shared.dynamo.Items;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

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

    private static DayRecord fromItem(Map<String, AttributeValue> item) {
        return new DayRecord(
                LocalDate.parse(str(item, Items.SK).substring(PREFIX.length())),
                instant(item, "closesAt"),
                instant(item, "closedManuallyAt"),
                instant(item, "correctedAt"),
                num(item, "version", 1));
    }
}
