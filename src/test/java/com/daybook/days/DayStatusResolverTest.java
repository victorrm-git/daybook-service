package com.daybook.days;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DayStatusResolverTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 8);
    private static final Instant CLOSES_AT = Instant.parse("2026-12-09T00:00:00Z");

    @Test
    void isOpenBeforeTheClosingInstant() {
        assertThat(DayStatusResolver.resolve(null, CLOSES_AT, CLOSES_AT.minusSeconds(1))).isEqualTo(DayStatus.OPEN);
    }

    @Test
    void closesAutomaticallyWithoutAnyStoredData() {
        assertThat(DayStatusResolver.resolve(null, CLOSES_AT, CLOSES_AT)).isEqualTo(DayStatus.CLOSED_AUTO);
    }

    @Test
    void manualCloseWins() {
        DayRecord record = new DayRecord(DATE, CLOSES_AT, CLOSES_AT.minusSeconds(3600), null, 1);

        assertThat(DayStatusResolver.resolve(record, CLOSES_AT, CLOSES_AT.minusSeconds(60))).isEqualTo(DayStatus.CLOSED_MANUAL);
    }

    @Test
    void correctedDayStaysCorrected() {
        DayRecord record = new DayRecord(DATE, CLOSES_AT, null, CLOSES_AT.plusSeconds(3600), 2);

        assertThat(DayStatusResolver.resolve(record, CLOSES_AT, CLOSES_AT.plusSeconds(7200))).isEqualTo(DayStatus.CORRECTED);
    }

    @Test
    void autoClosedDayIsPendingOnlyInsideTheCorrectionWindow() {
        Instant insideWindow = CLOSES_AT.plusSeconds(23 * 3600);
        Instant afterWindow = CLOSES_AT.plusSeconds(24 * 3600);

        assertThat(DayStatusResolver.isPending(DayStatus.CLOSED_AUTO, CLOSES_AT, 1, insideWindow)).isTrue();
        assertThat(DayStatusResolver.isPending(DayStatus.CLOSED_AUTO, CLOSES_AT, 1, afterWindow)).isFalse();
        assertThat(DayStatusResolver.isEditable(DayStatus.CLOSED_AUTO, CLOSES_AT, 1, afterWindow)).isFalse();
    }
}
