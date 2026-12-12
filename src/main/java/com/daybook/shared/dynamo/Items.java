package com.daybook.shared.dynamo;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/** Helpers to read and write DynamoDB attribute maps of the single table. */
public final class Items {

    public static final String PK = "PK";
    public static final String SK = "SK";

    private Items() {
    }

    public static String userPk(String userId) {
        return "USER#" + userId;
    }

    public static Map<String, AttributeValue> key(String pk, String sk) {
        return Map.of(PK, s(pk), SK, s(sk));
    }

    public static AttributeValue s(String value) {
        return AttributeValue.fromS(value);
    }

    public static AttributeValue n(long value) {
        return AttributeValue.fromN(Long.toString(value));
    }

    public static AttributeValue bool(boolean value) {
        return AttributeValue.fromBool(value);
    }

    public static String str(Map<String, AttributeValue> item, String name) {
        AttributeValue value = item.get(name);
        return value == null ? null : value.s();
    }

    public static long num(Map<String, AttributeValue> item, String name, long defaultValue) {
        AttributeValue value = item.get(name);
        return value == null || value.n() == null ? defaultValue : Long.parseLong(value.n());
    }

    public static boolean bool(Map<String, AttributeValue> item, String name, boolean defaultValue) {
        AttributeValue value = item.get(name);
        return value == null || value.bool() == null ? defaultValue : value.bool();
    }

    public static Instant instant(Map<String, AttributeValue> item, String name) {
        String value = str(item, name);
        return value == null ? null : Instant.parse(value);
    }

    public static LocalDate date(Map<String, AttributeValue> item, String name) {
        String value = str(item, name);
        return value == null ? null : LocalDate.parse(value);
    }
}
