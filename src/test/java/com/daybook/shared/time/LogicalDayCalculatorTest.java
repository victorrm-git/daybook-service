package com.daybook.shared.time;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LogicalDayCalculatorTest {

    private static final ZoneId CANARY = ZoneId.of("Atlantic/Canary");
    private static final ZoneId MADRID = ZoneId.of("Europe/Madrid");

    @ParameterizedTest(name = "cut-off {0}, local time {1} -> {2}")
    @CsvSource({
            "00:00, 2026-12-08T23:30, 2026-12-08",
            "00:00, 2026-12-09T00:00, 2026-12-09",
            "01:00, 2026-12-09T00:30, 2026-12-08",
            "01:00, 2026-12-09T01:00, 2026-12-09",
            "23:00, 2026-12-08T22:59, 2026-12-08",
            "23:00, 2026-12-08T23:30, 2026-12-09",
    })
    void computesTheLogicalDay(String cutoff, String localDateTime, String expected) {
        Instant now = ZonedDateTime.of(java.time.LocalDateTime.parse(localDateTime), CANARY).toInstant();

        LocalDate day = LogicalDayCalculator.logicalDate(now, CANARY, LocalTime.parse(cutoff));

        assertThat(day).isEqualTo(LocalDate.parse(expected));
    }

    @Test
    void midnightCutoffClosesAtTheStartOfTheNextDay() {
        Instant closesAt = LogicalDayCalculator.closesAt(LocalDate.of(2026, 12, 8), CANARY, LocalTime.MIDNIGHT);

        assertThat(closesAt).isEqualTo(Instant.parse("2026-12-09T00:00:00Z"));
    }

    @Test
    void eveningCutoffClosesTheSameDay() {
        Instant closesAt = LogicalDayCalculator.closesAt(LocalDate.of(2026, 12, 8), MADRID, LocalTime.of(23, 0));

        assertThat(closesAt).isEqualTo(Instant.parse("2026-12-08T22:00:00Z"));
    }

    @Test
    void handlesTheDaylightSavingChange() {
        // Europe/Madrid switches to summer time on 2026-03-29 (UTC+1 -> UTC+2).
        Instant before = LogicalDayCalculator.closesAt(LocalDate.of(2026, 3, 27), MADRID, LocalTime.MIDNIGHT);
        Instant after = LogicalDayCalculator.closesAt(LocalDate.of(2026, 3, 29), MADRID, LocalTime.MIDNIGHT);

        assertThat(before).isEqualTo(Instant.parse("2026-03-27T23:00:00Z"));
        assertThat(after).isEqualTo(Instant.parse("2026-03-29T22:00:00Z"));
    }

    @Test
    void justBeforeClosingStillBelongsToTheDay() {
        LocalDate date = LocalDate.of(2026, 12, 8);
        Instant closesAt = LogicalDayCalculator.closesAt(date, CANARY, LocalTime.of(1, 0));

        assertThat(LogicalDayCalculator.logicalDate(closesAt.minusSeconds(1), CANARY, LocalTime.of(1, 0))).isEqualTo(date);
        assertThat(LogicalDayCalculator.logicalDate(closesAt, CANARY, LocalTime.of(1, 0))).isEqualTo(date.plusDays(1));
    }
}
