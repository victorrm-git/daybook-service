package com.daybook.identity;

import java.time.Instant;
import java.time.LocalDate;

/**
 * @param createdOn first logical day of the user; earlier days never count as unclosed
 */
public record UserProfile(
        String id,
        String email,
        String givenName,
        String familyName,
        String alias,
        UserSettings settings,
        LocalDate createdOn,
        long version,
        Instant createdAt,
        Instant updatedAt) {
}
