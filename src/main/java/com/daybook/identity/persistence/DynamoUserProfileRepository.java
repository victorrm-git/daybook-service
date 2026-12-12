package com.daybook.identity.persistence;

import static com.daybook.shared.dynamo.Items.bool;
import static com.daybook.shared.dynamo.Items.date;
import static com.daybook.shared.dynamo.Items.instant;
import static com.daybook.shared.dynamo.Items.key;
import static com.daybook.shared.dynamo.Items.n;
import static com.daybook.shared.dynamo.Items.num;
import static com.daybook.shared.dynamo.Items.s;
import static com.daybook.shared.dynamo.Items.str;
import static com.daybook.shared.dynamo.Items.userPk;

import com.daybook.identity.UserProfile;
import com.daybook.identity.UserProfileRepository;
import com.daybook.identity.UserSettings;
import com.daybook.shared.dynamo.DynamoProperties;
import com.daybook.shared.dynamo.Items;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

@Repository
class DynamoUserProfileRepository implements UserProfileRepository {

    private static final String SK_PROFILE = "PROFILE";

    private final DynamoDbClient dynamo;
    private final String table;

    DynamoUserProfileRepository(DynamoDbClient dynamo, DynamoProperties properties) {
        this.dynamo = dynamo;
        this.table = properties.tableName();
    }

    @Override
    public Optional<UserProfile> findById(String userId) {
        Map<String, AttributeValue> item = dynamo.getItem(builder -> builder
                .tableName(table)
                .key(key(userPk(userId), SK_PROFILE))
                .consistentRead(true)).item();
        return item == null || item.isEmpty() ? Optional.empty() : Optional.of(fromItem(userId, item));
    }

    @Override
    public boolean createIfAbsent(UserProfile profile) {
        try {
            dynamo.putItem(builder -> builder
                    .tableName(table)
                    .item(toItem(profile))
                    .conditionExpression("attribute_not_exists(PK)"));
            return true;
        } catch (ConditionalCheckFailedException alreadyExists) {
            return false;
        }
    }

    @Override
    public boolean update(UserProfile profile) {
        try {
            dynamo.putItem(builder -> builder
                    .tableName(table)
                    .item(toItem(profile))
                    .conditionExpression("version = :expected")
                    .expressionAttributeValues(Map.of(":expected", n(profile.version() - 1))));
            return true;
        } catch (ConditionalCheckFailedException conflict) {
            return false;
        }
    }

    private static Map<String, AttributeValue> toItem(UserProfile profile) {
        UserSettings settings = profile.settings();
        Map<String, AttributeValue> item = new HashMap<>(key(userPk(profile.id()), SK_PROFILE));
        item.put("type", s("PROFILE"));
        putIfPresent(item, "email", profile.email());
        putIfPresent(item, "givenName", profile.givenName());
        putIfPresent(item, "familyName", profile.familyName());
        putIfPresent(item, "alias", profile.alias());
        item.put("timezone", s(settings.timezone().getId()));
        item.put("cutoffTime", s(settings.cutoffTime().toString()));
        item.put("correctionWindowDays", n(settings.correctionWindowDays()));
        item.put("recommendedTasks", n(settings.recommendedTasks()));
        item.put("worklogEnabled", Items.bool(settings.worklogEnabled()));
        item.put("createdOn", s(profile.createdOn().toString()));
        item.put("version", n(profile.version()));
        item.put("createdAt", s(profile.createdAt().toString()));
        item.put("updatedAt", s(profile.updatedAt().toString()));
        return item;
    }

    private static UserProfile fromItem(String userId, Map<String, AttributeValue> item) {
        UserSettings settings = new UserSettings(
                ZoneId.of(str(item, "timezone")),
                LocalTime.parse(str(item, "cutoffTime")),
                (int) num(item, "correctionWindowDays", UserSettings.DEFAULT_CORRECTION_WINDOW_DAYS),
                (int) num(item, "recommendedTasks", UserSettings.DEFAULT_RECOMMENDED_TASKS),
                bool(item, "worklogEnabled", true));
        return new UserProfile(
                userId,
                str(item, "email"),
                str(item, "givenName"),
                str(item, "familyName"),
                str(item, "alias"),
                settings,
                date(item, "createdOn"),
                num(item, "version", 1),
                instant(item, "createdAt"),
                instant(item, "updatedAt"));
    }

    private static void putIfPresent(Map<String, AttributeValue> item, String name, String value) {
        if (value != null && !value.isBlank()) {
            item.put(name, s(value));
        }
    }
}
