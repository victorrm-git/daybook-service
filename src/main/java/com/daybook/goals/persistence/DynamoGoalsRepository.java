package com.daybook.goals.persistence;

import static com.daybook.shared.dynamo.Items.date;
import static com.daybook.shared.dynamo.Items.instant;
import static com.daybook.shared.dynamo.Items.key;
import static com.daybook.shared.dynamo.Items.n;
import static com.daybook.shared.dynamo.Items.num;
import static com.daybook.shared.dynamo.Items.s;
import static com.daybook.shared.dynamo.Items.str;
import static com.daybook.shared.dynamo.Items.userPk;

import com.daybook.goals.Goal;
import com.daybook.goals.Goal.GoalStatus;
import com.daybook.goals.Goal.Metric;
import com.daybook.goals.GoalsRepository;
import com.daybook.goals.Horizon;
import com.daybook.goals.Horizon.ReviewUnit;
import com.daybook.goals.Review;
import com.daybook.shared.dynamo.DynamoProperties;
import com.daybook.shared.dynamo.Items;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * Horizon: {@code SK=HORIZON#{id}}. Goal: {@code SK=GOAL#{id}} (horizon as attribute, so a goal can
 * move between horizons). Review: {@code SK=REVIEW#{goalId}#{date}}.
 */
@Repository
class DynamoGoalsRepository implements GoalsRepository {

    private static final String HORIZON = "HORIZON#";
    private static final String GOAL = "GOAL#";
    private static final String REVIEW = "REVIEW#";

    private final DynamoDbClient dynamo;
    private final String table;

    DynamoGoalsRepository(DynamoDbClient dynamo, DynamoProperties properties) {
        this.dynamo = dynamo;
        this.table = properties.tableName();
    }

    // ---- Horizons ------------------------------------------------------------------------------

    @Override
    public List<Horizon> findHorizons(String userId) {
        return query(userId, HORIZON).stream().map(DynamoGoalsRepository::toHorizon).toList();
    }

    @Override
    public Optional<Horizon> findHorizon(String userId, String horizonId) {
        return get(userId, HORIZON + horizonId).map(DynamoGoalsRepository::toHorizon);
    }

    @Override
    public void saveHorizon(String userId, Horizon horizon) {
        Map<String, AttributeValue> item = new HashMap<>(key(userPk(userId), HORIZON + horizon.id()));
        item.put("type", s("HORIZON"));
        item.put("name", s(horizon.name()));
        item.put("reviewUnit", s(horizon.reviewUnit().name()));
        item.put("reviewAmount", n(horizon.reviewAmount()));
        putIfPresent(item, "color", horizon.color());
        item.put("order", n(horizon.order()));
        item.put("createdOn", s(horizon.createdOn().toString()));
        if (horizon.lastReviewedOn() != null) {
            item.put("lastReviewedOn", s(horizon.lastReviewedOn().toString()));
        }
        item.put("version", n(horizon.version()));
        dynamo.putItem(builder -> builder.tableName(table).item(item));
    }

    @Override
    public void deleteHorizon(String userId, String horizonId) {
        dynamo.deleteItem(builder -> builder.tableName(table).key(key(userPk(userId), HORIZON + horizonId)));
    }

    // ---- Goals ---------------------------------------------------------------------------------

    @Override
    public List<Goal> findGoals(String userId) {
        return query(userId, GOAL).stream().map(DynamoGoalsRepository::toGoal).toList();
    }

    @Override
    public Optional<Goal> findGoal(String userId, String goalId) {
        return get(userId, GOAL + goalId).map(DynamoGoalsRepository::toGoal);
    }

    @Override
    public void saveGoal(String userId, Goal goal) {
        Map<String, AttributeValue> item = new HashMap<>(key(userPk(userId), GOAL + goal.id()));
        item.put("type", s("GOAL"));
        item.put("title", s(goal.title()));
        putIfPresent(item, "description", goal.description());
        item.put("horizonId", s(goal.horizonId()));
        if (goal.targetDate() != null) {
            item.put("targetDate", s(goal.targetDate().toString()));
        }
        item.put("status", s(goal.status().name()));
        if (goal.metric() != null) {
            item.put("metricUnit", s(goal.metric().unit()));
            item.put("metricTarget", AttributeValue.fromN(Double.toString(goal.metric().target())));
            item.put("metricCurrent", AttributeValue.fromN(Double.toString(goal.metric().current())));
        }
        item.put("lastProgress", n(goal.lastProgress()));
        if (goal.lastReviewOn() != null) {
            item.put("lastReviewOn", s(goal.lastReviewOn().toString()));
        }
        if (goal.lastRating() != null) {
            item.put("lastRating", n(goal.lastRating()));
        }
        item.put("version", n(goal.version()));
        item.put("createdAt", s(goal.createdAt().toString()));
        dynamo.putItem(builder -> builder.tableName(table).item(item));
    }

    @Override
    public void deleteGoal(String userId, String goalId) {
        for (Map<String, AttributeValue> review : query(userId, REVIEW + goalId + "#")) {
            Map<String, AttributeValue> reviewKey = key(userPk(userId), str(review, Items.SK));
            dynamo.deleteItem(builder -> builder.tableName(table).key(reviewKey));
        }
        dynamo.deleteItem(builder -> builder.tableName(table).key(key(userPk(userId), GOAL + goalId)));
    }

    // ---- Reviews -------------------------------------------------------------------------------

    @Override
    public List<Review> findReviews(String userId, String goalId) {
        return query(userId, REVIEW + goalId + "#").stream()
                .map(item -> toReview(goalId, item))
                .sorted(Comparator.comparing(Review::date).reversed())
                .toList();
    }

    @Override
    public void saveReview(String userId, Review review) {
        Map<String, AttributeValue> item = new HashMap<>(
                key(userPk(userId), REVIEW + review.goalId() + "#" + review.date()));
        item.put("type", s("REVIEW"));
        item.put("goalId", s(review.goalId()));
        item.put("date", s(review.date().toString()));
        item.put("progress", n(review.progress()));
        if (review.metricValue() != null) {
            item.put("metricValue", AttributeValue.fromN(Double.toString(review.metricValue())));
        }
        if (review.rating() != null) {
            item.put("rating", n(review.rating()));
        }
        putIfPresent(item, "note", review.note());
        item.put("createdAt", s(review.createdAt().toString()));
        dynamo.putItem(builder -> builder.tableName(table).item(item));
    }

    // ---- Mapping -------------------------------------------------------------------------------

    private List<Map<String, AttributeValue>> query(String userId, String prefix) {
        QueryRequest request = QueryRequest.builder()
                .tableName(table)
                .keyConditionExpression("PK = :pk AND begins_with(SK, :prefix)")
                .expressionAttributeValues(Map.of(":pk", s(userPk(userId)), ":prefix", s(prefix)))
                .build();
        return dynamo.queryPaginator(request).items().stream().toList();
    }

    private Optional<Map<String, AttributeValue>> get(String userId, String sk) {
        Map<String, AttributeValue> item = dynamo.getItem(builder -> builder
                .tableName(table).key(key(userPk(userId), sk)).consistentRead(true)).item();
        return item == null || item.isEmpty() ? Optional.empty() : Optional.of(item);
    }

    private static Horizon toHorizon(Map<String, AttributeValue> item) {
        return new Horizon(
                str(item, Items.SK).substring(HORIZON.length()),
                str(item, "name"),
                ReviewUnit.valueOf(str(item, "reviewUnit")),
                (int) num(item, "reviewAmount", 1),
                str(item, "color"),
                (int) num(item, "order", 0),
                date(item, "createdOn"),
                date(item, "lastReviewedOn"),
                num(item, "version", 1));
    }

    private static Goal toGoal(Map<String, AttributeValue> item) {
        Metric metric = null;
        if (item.containsKey("metricUnit")) {
            metric = new Metric(str(item, "metricUnit"), decimal(item, "metricTarget"), decimal(item, "metricCurrent"));
        }
        return new Goal(
                str(item, Items.SK).substring(GOAL.length()),
                str(item, "title"),
                str(item, "description"),
                str(item, "horizonId"),
                date(item, "targetDate"),
                GoalStatus.valueOf(str(item, "status")),
                metric,
                (int) num(item, "lastProgress", 0),
                date(item, "lastReviewOn"),
                item.containsKey("lastRating") ? (int) num(item, "lastRating", 0) : null,
                num(item, "version", 1),
                instant(item, "createdAt"));
    }

    private static Review toReview(String goalId, Map<String, AttributeValue> item) {
        return new Review(
                goalId,
                date(item, "date"),
                (int) num(item, "progress", 0),
                item.containsKey("metricValue") ? decimal(item, "metricValue") : null,
                item.containsKey("rating") ? (int) num(item, "rating", 0) : null,
                str(item, "note"),
                instant(item, "createdAt"));
    }

    private static double decimal(Map<String, AttributeValue> item, String name) {
        AttributeValue value = item.get(name);
        return value == null || value.n() == null ? 0 : Double.parseDouble(value.n());
    }

    private static void putIfPresent(Map<String, AttributeValue> item, String name, String value) {
        if (value != null && !value.isBlank()) {
            item.put(name, s(value));
        }
    }
}
