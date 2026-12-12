package com.daybook.habits.persistence;

import static com.daybook.shared.dynamo.Items.date;
import static com.daybook.shared.dynamo.Items.key;
import static com.daybook.shared.dynamo.Items.num;
import static com.daybook.shared.dynamo.Items.s;
import static com.daybook.shared.dynamo.Items.str;
import static com.daybook.shared.dynamo.Items.userPk;

import com.daybook.habits.Habit;
import com.daybook.habits.Habit.HabitStatus;
import com.daybook.habits.HabitQueries;
import com.daybook.habits.ScheduleEntry;
import com.daybook.habits.ScheduleEntry.ScheduleType;
import com.daybook.shared.dynamo.DynamoProperties;
import com.daybook.shared.dynamo.Items;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.KeysAndAttributes;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * Habit: {@code SK=HABIT#{id}}. Habit log: {@code SK=HABITLOG#{habitId}#{date}}.
 */
@Repository
class DynamoHabitRepository implements HabitQueries {

    private static final int BATCH_GET_LIMIT = 100;

    private final DynamoDbClient dynamo;
    private final String table;

    DynamoHabitRepository(DynamoDbClient dynamo, DynamoProperties properties) {
        this.dynamo = dynamo;
        this.table = properties.tableName();
    }

    @Override
    public List<Habit> activeHabits(String userId) {
        QueryRequest request = QueryRequest.builder()
                .tableName(table)
                .keyConditionExpression("PK = :pk AND begins_with(SK, :prefix)")
                .expressionAttributeValues(Map.of(":pk", s(userPk(userId)), ":prefix", s("HABIT#")))
                .build();
        return dynamo.queryPaginator(request).items().stream()
                .map(DynamoHabitRepository::fromItem)
                .filter(habit -> habit.status() == HabitStatus.ACTIVE)
                .toList();
    }

    @Override
    public Map<String, Boolean> logsOn(String userId, LocalDate date, Collection<String> habitIds) {
        Map<String, Boolean> result = new HashMap<>();
        List<String> ids = List.copyOf(habitIds);
        for (int start = 0; start < ids.size(); start += BATCH_GET_LIMIT) {
            List<Map<String, AttributeValue>> keys = ids.subList(start, Math.min(start + BATCH_GET_LIMIT, ids.size()))
                    .stream()
                    .map(habitId -> key(userPk(userId), logSk(habitId, date)))
                    .toList();
            Map<String, KeysAndAttributes> requestItems = Map.of(table, KeysAndAttributes.builder().keys(keys).build());
            while (!requestItems.isEmpty()) {
                Map<String, KeysAndAttributes> current = requestItems;
                BatchGetItemResponse response = dynamo.batchGetItem(builder -> builder.requestItems(current));
                response.responses().getOrDefault(table, List.of()).forEach(item ->
                        result.put(habitIdFromLogSk(str(item, Items.SK)), Items.bool(item, "done", false)));
                requestItems = response.unprocessedKeys();
            }
        }
        return result;
    }

    static String logSk(String habitId, LocalDate date) {
        return "HABITLOG#" + habitId + "#" + date;
    }

    /** {@code HABITLOG#{habitId}#{date}} → habitId. */
    private static String habitIdFromLogSk(String sk) {
        String rest = sk.substring("HABITLOG#".length());
        return rest.substring(0, rest.lastIndexOf('#'));
    }

    private static Habit fromItem(Map<String, AttributeValue> item) {
        String sk = str(item, Items.SK);
        return new Habit(
                sk.substring("HABIT#".length()),
                str(item, "name"),
                str(item, "icon"),
                str(item, "color"),
                HabitStatus.valueOf(str(item, "status")),
                scheduleHistory(item.get("scheduleHistory")),
                date(item, "createdOn"),
                date(item, "lastDoneOn"),
                (int) num(item, "streakAtLastDone", 0),
                (int) num(item, "bestStreak", 0));
    }

    private static List<ScheduleEntry> scheduleHistory(AttributeValue value) {
        if (value == null || !value.hasL()) {
            return List.of();
        }
        List<ScheduleEntry> entries = new ArrayList<>();
        for (AttributeValue element : value.l()) {
            Map<String, AttributeValue> entry = element.m();
            Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
            AttributeValue daysValue = entry.get("days");
            if (daysValue != null && daysValue.hasSs()) {
                daysValue.ss().forEach(day -> days.add(DayOfWeek.valueOf(day)));
            }
            entries.add(new ScheduleEntry(
                    LocalDate.parse(entry.get("from").s()),
                    ScheduleType.valueOf(entry.get("type").s()),
                    days));
        }
        return entries;
    }
}
