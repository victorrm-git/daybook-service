package com.daybook.goals;

import java.time.Instant;
import java.time.LocalDate;

/** Periodic review of a goal. One per goal and day: reviewing again the same day replaces it. */
public record Review(
        String goalId,
        LocalDate date,
        int progress,
        Double metricValue,
        Integer rating,
        String note,
        Instant createdAt) {
}
