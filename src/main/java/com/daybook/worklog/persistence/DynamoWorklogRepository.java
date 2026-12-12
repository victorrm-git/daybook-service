package com.daybook.worklog.persistence;

import static com.daybook.shared.dynamo.Items.key;
import static com.daybook.shared.dynamo.Items.s;
import static com.daybook.shared.dynamo.Items.str;
import static com.daybook.shared.dynamo.Items.userPk;

import com.daybook.shared.dynamo.DynamoProperties;
import com.daybook.worklog.Worklog;
import com.daybook.worklog.WorklogQueries;
import com.daybook.worklog.WorklogRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/** Worklog entry: {@code SK=WORKLOG#{date}}. */
@Repository
class DynamoWorklogRepository implements WorklogQueries, WorklogRepository {

    private final DynamoDbClient dynamo;
    private final String table;

    DynamoWorklogRepository(DynamoDbClient dynamo, DynamoProperties properties) {
        this.dynamo = dynamo;
        this.table = properties.tableName();
    }

    @Override
    public Optional<Worklog> find(String userId, LocalDate date) {
        Map<String, AttributeValue> item = dynamo.getItem(builder -> builder
                .tableName(table)
                .key(key(userPk(userId), "WORKLOG#" + date))).item();
        if (item == null || item.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new Worklog(str(item, "done"), str(item, "learned")));
    }

    @Override
    public void save(String userId, LocalDate date, Worklog worklog, Instant now) {
        Map<String, AttributeValue> item = new HashMap<>(key(userPk(userId), "WORKLOG#" + date));
        item.put("type", s("WORKLOG"));
        item.put("date", s(date.toString()));
        item.put("done", s(worklog.done()));
        item.put("learned", s(worklog.learned()));
        item.put("updatedAt", s(now.toString()));
        dynamo.putItem(builder -> builder.tableName(table).item(item));
    }
}
