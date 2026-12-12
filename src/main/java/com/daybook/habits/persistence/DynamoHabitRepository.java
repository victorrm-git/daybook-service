package com.daybook.habits.persistence;

import static com.daybook.shared.dynamo.Items.date;
import static com.daybook.shared.dynamo.Items.instant;
import static com.daybook.shared.dynamo.Items.key;
import static com.daybook.shared.dynamo.Items.n;
import static com.daybook.shared.dynamo.Items.num;
import static com.daybook.shared.dynamo.Items.s;
import static com.daybook.shared.dynamo.Items.str;
import static com.daybook.shared.dynamo.Items.userPk;

import com.daybook.habits.Habit;
import com.daybook.habits.Habit.HabitStatus;
import com.daybook.habits.HabitQueries;
import com.daybook.habits.HabitRepository;
import com.daybook.habits.ScheduleEntry;
import com.daybook.habits.ScheduleEntry.ScheduleType;
import com.daybook.habits.StreakCalculator.StreakState;
import com.daybook.shared.dynamo.DynamoProperties;
import com.daybook.shared.dynamo.Items;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.BatchGetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;
import software.amazon.awssdk.services.dynamodb.model.KeysAndAttributes;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * Habit: {@code SK=HABIT#{id}}. Habit log: {@code SK=HABITLOG#{habitId}#{date}}.
 */
@Repository
class DynamoHabitRepository implements HabitQueries, HabitRepository {

    private static final int BATCH_GET_LIMIT = 100;
    private static final String HABIT_PREFIX = "HABIT#";
    private static final String LOG_PREFIX = "HABITLOG#";

    private final DynamoDbClient dynamo;
    private final String table;

    DynamoHabitRepository(DynamoDbClient dynamo, DynamoProperties properties) {
        this.dynamo = dynamo;
        this.table = properties.tableName();
    }

    // ---- Queries -------------------------------------------------------------------------------

    @Override
    public List<Habit> activeHabits(String userId) {
        return findAll(userId).stream().filter(habit -> habit.status() == HabitStatus.ACTIVE).toList();
    }

    @Override
    public List<Habit> findAll(String userId) {
        QueryRequest request = QueryRequest.builder()
                .tableName(table)
                .keyConditionExpression("PK = :pk AND begins_with(SK, :prefix)")
                .expressionAttributeValues(Map.of(":pk", s(userPk(userId)), ":prefix", s(HABIT_PREFIX)))
                .build();
        return dynamo.queryPaginator(request).items().stream()
                .map(DynamoHabitRepository::fromItem)
                .toList();
    }

    @Override
    public Optional<Habit> findById(String userId, String habitId) {
        Map<String, AttributeValue> item = dynamo.getItem(builder -> builder
                .tableName(table)
                .key(key(userPk(userId), HABIT_PREFIX + habitId))
                .consistentRead(true)).item();
        return item == null || item.isEmpty() ? Optional.empty() : Optional.of(fromItem(item));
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

    @Override
    public Map<LocalDate, Boolean> findLogs(String userId, String habitId) {
        QueryRequest request = QueryRequest.builder()
                .tableName(table)
                .keyConditionExpression("PK = :pk AND begins_with(SK, :prefix)")
                .expressionAttributeValues(Map.of(
                        ":pk", s(userPk(userId)),
                        ":prefix", s(LOG_PREFIX + habitId + "#")))
                .build();
        Map<LocalDate, Boolean> logs = new HashMap<>();
        dynamo.queryPaginator(request).items().forEach(item -> {
            String sk = str(item, Items.SK);
            logs.put(LocalDate.parse(sk.substring(sk.lastIndexOf('#') + 1)), Items.bool(item, "done", false));
        });
        return logs;
    }

    // ---- Commands ------------------------------------------------------------------------------

    @Override
    public void insert(String userId, Habit habit) {
        Map<String, AttributeValue> item = new HashMap<>(key(userPk(userId), HABIT_PREFIX + habit.id()));
        item.put("type", s("HABIT"));
        item.put("name", s(habit.name()));
        if (habit.icon() != null) {
            item.put("icon", s(habit.icon()));
        }
        if (habit.color() != null) {
            item.put("color", s(habit.color()));
        }
        item.put("status", s(habit.status().name()));
        item.put("scheduleHistory", scheduleHistory(habit.scheduleHistory()));
        item.put("createdOn", s(habit.createdOn().toString()));
        item.put("streakAtLastDone", n(habit.streakAtLastDone()));
        item.put("bestStreak", n(habit.bestStreak()));
        item.put("version", n(habit.version()));
        item.put("createdAt", s(habit.createdAt().toString()));
        dynamo.putItem(builder -> builder.tableName(table).item(item)
                .conditionExpression("attribute_not_exists(PK)"));
    }

    @Override
    public boolean update(String userId, Habit habit) {
        Map<String, String> names = new HashMap<>(Map.of("#name", "name", "#status", "status"));
        Map<String, AttributeValue> values = new HashMap<>();
        List<String> set = new ArrayList<>(List.of(
                "#name = :name", "#status = :status", "scheduleHistory = :schedule", "version = :version"));
        List<String> remove = new ArrayList<>();
        values.put(":name", s(habit.name()));
        values.put(":status", s(habit.status().name()));
        values.put(":schedule", scheduleHistory(habit.scheduleHistory()));
        values.put(":version", n(habit.version()));
        values.put(":expected", n(habit.version() - 1));
        setOrRemove("icon", habit.icon(), set, remove, values);
        setOrRemove("color", habit.color(), set, remove, values);

        String expression = "SET " + String.join(", ", set) + (remove.isEmpty() ? "" : " REMOVE " + String.join(", ", remove));
        try {
            dynamo.updateItem(builder -> builder
                    .tableName(table)
                    .key(key(userPk(userId), HABIT_PREFIX + habit.id()))
                    .updateExpression(expression)
                    .conditionExpression("attribute_exists(PK) AND version = :expected")
                    .expressionAttributeNames(names)
                    .expressionAttributeValues(values));
            return true;
        } catch (ConditionalCheckFailedException conflict) {
            return false;
        }
    }

    @Override
    public void saveLogs(String userId, LocalDate date, Map<String, Boolean> doneByHabitId, Instant now) {
        doneByHabitId.forEach((habitId, done) -> {
            Map<String, AttributeValue> item = new HashMap<>(key(userPk(userId), logSk(habitId, date)));
            item.put("type", s("HABIT_LOG"));
            item.put("habitId", s(habitId));
            item.put("date", s(date.toString()));
            item.put("done", Items.bool(done));
            item.put("updatedAt", s(now.toString()));
            dynamo.putItem(builder -> builder.tableName(table).item(item));
        });
    }

    @Override
    public void saveStreak(String userId, String habitId, StreakState streak) {
        Map<String, AttributeValue> values = new HashMap<>();
        values.put(":streak", n(streak.streakAtLastDone()));
        values.put(":best", n(streak.bestStreak()));
        String expression = "SET streakAtLastDone = :streak, bestStreak = :best";
        if (streak.lastDoneOn() != null) {
            values.put(":lastDone", s(streak.lastDoneOn().toString()));
            expression += ", lastDoneOn = :lastDone";
        } else {
            expression += " REMOVE lastDoneOn";
        }
        String finalExpression = expression;
        dynamo.updateItem(builder -> builder
                .tableName(table)
                .key(key(userPk(userId), HABIT_PREFIX + habitId))
                .updateExpression(finalExpression)
                .conditionExpression("attribute_exists(PK)")
                .expressionAttributeValues(values));
    }

    // ---- Mapping -------------------------------------------------------------------------------

    static String logSk(String habitId, LocalDate date) {
        return LOG_PREFIX + habitId + "#" + date;
    }

    /** {@code HABITLOG#{habitId}#{date}} → habitId. */
    private static String habitIdFromLogSk(String sk) {
        String rest = sk.substring(LOG_PREFIX.length());
        return rest.substring(0, rest.lastIndexOf('#'));
    }

    private static void setOrRemove(String attribute, String value, List<String> set, List<String> remove,
                                    Map<String, AttributeValue> values) {
        if (value == null) {
            remove.add(attribute);
        } else {
            set.add(attribute + " = :" + attribute);
            values.put(":" + attribute, s(value));
        }
    }

    private static AttributeValue scheduleHistory(List<ScheduleEntry> history) {
        List<AttributeValue> entries = history.stream().map(entry -> {
            Map<String, AttributeValue> map = new HashMap<>();
            map.put("from", s(entry.from().toString()));
            map.put("type", s(entry.type().name()));
            if (!entry.days().isEmpty()) {
                // String sets cannot be empty in DynamoDB.
                map.put("days", AttributeValue.fromSs(entry.days().stream().map(DayOfWeek::name).sorted().toList()));
            }
            return AttributeValue.fromM(map);
        }).toList();
        return AttributeValue.fromL(entries);
    }

    private static Habit fromItem(Map<String, AttributeValue> item) {
        String sk = str(item, Items.SK);
        return new Habit(
                sk.substring(HABIT_PREFIX.length()),
                str(item, "name"),
                str(item, "icon"),
                str(item, "color"),
                HabitStatus.valueOf(str(item, "status").toUpperCase(Locale.ROOT)),
                scheduleHistory(item.get("scheduleHistory")),
                date(item, "createdOn"),
                date(item, "lastDoneOn"),
                (int) num(item, "streakAtLastDone", 0),
                (int) num(item, "bestStreak", 0),
                num(item, "version", 1),
                instant(item, "createdAt"));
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
