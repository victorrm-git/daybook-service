package com.daybook.shared.dynamo;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeDefinition;
import software.amazon.awssdk.services.dynamodb.model.BillingMode;
import software.amazon.awssdk.services.dynamodb.model.KeySchemaElement;
import software.amazon.awssdk.services.dynamodb.model.KeyType;
import software.amazon.awssdk.services.dynamodb.model.ResourceNotFoundException;
import software.amazon.awssdk.services.dynamodb.model.ScalarAttributeType;

/** Creates the table in DynamoDB Local on start-up. In AWS the table is created by the infrastructure. */
@Component
@Profile("local")
class LocalTableInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LocalTableInitializer.class);

    private final DynamoDbClient dynamo;
    private final DynamoProperties properties;

    LocalTableInitializer(DynamoDbClient dynamo, DynamoProperties properties) {
        this.dynamo = dynamo;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        String table = properties.tableName();
        try {
            dynamo.describeTable(builder -> builder.tableName(table));
            log.info("DynamoDB table {} already exists", table);
        } catch (ResourceNotFoundException notFound) {
            dynamo.createTable(builder -> builder
                    .tableName(table)
                    .billingMode(BillingMode.PAY_PER_REQUEST)
                    .attributeDefinitions(
                            AttributeDefinition.builder().attributeName(Items.PK).attributeType(ScalarAttributeType.S).build(),
                            AttributeDefinition.builder().attributeName(Items.SK).attributeType(ScalarAttributeType.S).build())
                    .keySchema(
                            KeySchemaElement.builder().attributeName(Items.PK).keyType(KeyType.HASH).build(),
                            KeySchemaElement.builder().attributeName(Items.SK).keyType(KeyType.RANGE).build()));
            log.info("Created DynamoDB table {}", table);
        }
    }
}
