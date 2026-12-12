package com.daybook.goals;

import java.time.LocalDate;

/**
 * A user-defined time horizon for goals (e.g. short term, reviewed every week).
 *
 * @param lastReviewedOn day on which the last complete review of the horizon finished; the
 *                       next review is due one period later (or one period after {@code createdOn})
 */
public record Horizon(
        String id,
        String name,
        ReviewUnit reviewUnit,
        int reviewAmount,
        String color,
        int order,
        LocalDate createdOn,
        LocalDate lastReviewedOn,
        long version) {

    public enum ReviewUnit {
        WEEK, MONTH
    }

    /** Day on which the next review is due. */
    public LocalDate nextReviewOn() {
        LocalDate anchor = lastReviewedOn != null ? lastReviewedOn : createdOn;
        return reviewUnit == ReviewUnit.WEEK ? anchor.plusWeeks(reviewAmount) : anchor.plusMonths(reviewAmount);
    }

    public boolean isDue(LocalDate today) {
        return !today.isBefore(nextReviewOn());
    }

    /** A goal still needs review in the current period if it was not reviewed since the due date. */
    public boolean needsReview(Goal goal) {
        return goal.status() == Goal.GoalStatus.ACTIVE
                && (goal.lastReviewOn() == null || goal.lastReviewOn().isBefore(nextReviewOn()));
    }

    public Horizon withLastReviewedOn(LocalDate date) {
        return new Horizon(id, name, reviewUnit, reviewAmount, color, order, createdOn, date, version);
    }
}
