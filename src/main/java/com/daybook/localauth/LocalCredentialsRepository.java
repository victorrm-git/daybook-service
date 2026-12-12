package com.daybook.localauth;

import static com.daybook.shared.dynamo.Items.key;
import static com.daybook.shared.dynamo.Items.s;
import static com.daybook.shared.dynamo.Items.str;

import com.daybook.shared.dynamo.DynamoProperties;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.ConditionalCheckFailedException;

/** Local accounts: {@code PK=LOCALAUTH#{email}}, {@code SK=CREDENTIALS}. Never used outside local. */
@Repository
@Profile("local")
class LocalCredentialsRepository {

    private static final String SK_CREDENTIALS = "CREDENTIALS";

    record LocalAccount(String userId, String email, String passwordHash,
                        String givenName, String familyName, String alias) {
    }

    private final DynamoDbClient dynamo;
    private final String table;

    LocalCredentialsRepository(DynamoDbClient dynamo, DynamoProperties properties) {
        this.dynamo = dynamo;
        this.table = properties.tableName();
    }

    /** Returns {@code false} if the email is already registered. */
    boolean create(LocalAccount account) {
        Map<String, AttributeValue> item = new HashMap<>(key(pk(account.email()), SK_CREDENTIALS));
        item.put("type", s("LOCAL_CREDENTIALS"));
        item.put("userId", s(account.userId()));
        item.put("email", s(normalize(account.email())));
        item.put("passwordHash", s(account.passwordHash()));
        item.put("givenName", s(account.givenName()));
        item.put("familyName", s(account.familyName()));
        item.put("alias", s(account.alias()));
        try {
            dynamo.putItem(builder -> builder.tableName(table).item(item)
                    .conditionExpression("attribute_not_exists(PK)"));
            return true;
        } catch (ConditionalCheckFailedException exists) {
            return false;
        }
    }

    Optional<LocalAccount> findByEmail(String email) {
        Map<String, AttributeValue> item = dynamo.getItem(builder -> builder
                .tableName(table).key(key(pk(email), SK_CREDENTIALS)).consistentRead(true)).item();
        if (item == null || item.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new LocalAccount(
                str(item, "userId"), str(item, "email"), str(item, "passwordHash"),
                str(item, "givenName"), str(item, "familyName"), str(item, "alias")));
    }

    private static String pk(String email) {
        return "LOCALAUTH#" + normalize(email);
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
