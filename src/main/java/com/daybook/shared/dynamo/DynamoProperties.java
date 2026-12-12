package com.daybook.shared.dynamo;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * @param tableName single table used by the whole service
 * @param region    AWS region
 * @param endpoint  optional endpoint override (DynamoDB Local); empty in AWS
 */
@Validated
@ConfigurationProperties("daybook.dynamodb")
public record DynamoProperties(@NotBlank String tableName, @NotBlank String region, String endpoint) {

    public boolean hasEndpoint() {
        return endpoint != null && !endpoint.isBlank();
    }
}
