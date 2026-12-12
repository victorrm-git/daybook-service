package com.daybook.goals;

import java.time.Instant;
import java.time.LocalDate;

/**
 * A goal inside a horizon.
 *
 * @param metric       optional measurable target (e.g. 4 of 12 modules)
 * @param lastProgress progress (0-100) recorded in the last review; used when there is no metric
 */
public record Goal(
        String id,
        String title,
        String description,
        String horizonId,
        LocalDate targetDate,
        GoalStatus status,
        Metric metric,
        int lastProgress,
        LocalDate lastReviewOn,
        Integer lastRating,
        long version,
        Instant createdAt) {

    public enum GoalStatus {
        ACTIVE, COMPLETED, ABANDONED
    }

    public record Metric(String unit, double target, double current) {
    }

    /** Progress 0-100: computed from the metric when there is one, otherwise the last review's. */
    public int progress() {
        if (metric != null && metric.target() > 0) {
            long value = Math.round(metric.current() / metric.target() * 100);
            return (int) Math.max(0, Math.min(100, value));
        }
        return Math.max(0, Math.min(100, lastProgress));
    }
}
