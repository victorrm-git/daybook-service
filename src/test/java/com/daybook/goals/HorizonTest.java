package com.daybook.goals;

import static org.assertj.core.api.Assertions.assertThat;

import com.daybook.goals.Goal.GoalStatus;
import com.daybook.goals.Goal.Metric;
import com.daybook.goals.Horizon.ReviewUnit;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class HorizonTest {

    private static final LocalDate CREATED = LocalDate.of(2026, 12, 1);

    @Test
    void firstReviewIsDueOnePeriodAfterCreation() {
        assertThat(horizon(ReviewUnit.WEEK, 1, null).nextReviewOn()).isEqualTo(LocalDate.of(2026, 12, 8));
        assertThat(horizon(ReviewUnit.MONTH, 3, null).nextReviewOn()).isEqualTo(LocalDate.of(2027, 3, 1));
    }

    @Test
    void nextReviewStartsFromTheLastCompletedReview() {
        Horizon horizon = horizon(ReviewUnit.WEEK, 2, LocalDate.of(2026, 12, 10));

        assertThat(horizon.nextReviewOn()).isEqualTo(LocalDate.of(2026, 12, 24));
        assertThat(horizon.isDue(LocalDate.of(2026, 12, 23))).isFalse();
        assertThat(horizon.isDue(LocalDate.of(2026, 12, 24))).isTrue();
    }

    @Test
    void goalNeedsReviewUntilItIsReviewedOnOrAfterTheDueDate() {
        Horizon horizon = horizon(ReviewUnit.WEEK, 1, null); // due 2026-12-08

        assertThat(horizon.needsReview(goal(null, GoalStatus.ACTIVE))).isTrue();
        assertThat(horizon.needsReview(goal(LocalDate.of(2026, 12, 5), GoalStatus.ACTIVE))).isTrue();
        assertThat(horizon.needsReview(goal(LocalDate.of(2026, 12, 9), GoalStatus.ACTIVE))).isFalse();
        assertThat(horizon.needsReview(goal(null, GoalStatus.COMPLETED))).isFalse();
    }

    @Test
    void progressComesFromTheMetricWhenThereIsOne() {
        Goal withMetric = new Goal("g", "AWS", null, "h", null, GoalStatus.ACTIVE, new Metric("modules", 12, 4), 90,
                null, null, 1, Instant.EPOCH);
        Goal withoutMetric = goal(null, GoalStatus.ACTIVE);

        assertThat(withMetric.progress()).isEqualTo(33);
        assertThat(withoutMetric.progress()).isEqualTo(40);
    }

    private static Horizon horizon(ReviewUnit unit, int amount, LocalDate lastReviewedOn) {
        return new Horizon("h", "Short term", unit, amount, null, 1, CREATED, lastReviewedOn, 1);
    }

    private static Goal goal(LocalDate lastReviewOn, GoalStatus status) {
        return new Goal("g", "Read 12 books", null, "h", null, status, null, 40, lastReviewOn, null, 1, Instant.EPOCH);
    }
}
