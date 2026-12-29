package com.daybook.days;

import static org.assertj.core.api.Assertions.assertThat;

import com.daybook.identity.UserSettings;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class DayClosingInstantTest {

    private static final LocalDate DATE = LocalDate.of(2026, 12, 8);
    private static final Instant MIDNIGHT = Instant.parse("2026-12-09T00:00:00Z");

    @Test
    void closesAtMidnightByDefault() {
        UserSettings defaults = UserSettings.defaults(ZoneOffset.UTC);

        assertThat(DayViewService.closesAt(null, DATE, defaults, MIDNIGHT.minusSeconds(60))).isEqualTo(MIDNIGHT);
    }

    @Test
    void aNewCutoffAppliesToTheCurrentDayEvenIfItWasAlreadyStored() {
        Instant now = MIDNIGHT.minusSeconds(3600);

        assertThat(DayViewService.closesAt(stored(MIDNIGHT), DATE, cutoff("02:00"), now))
                .isEqualTo(MIDNIGHT.plusSeconds(2 * 3600));
    }

    @Test
    void anEarlierCutoffDoesNotLeaveThePreviousDayOpen() {
        Instant now = MIDNIGHT.plusSeconds(1800);

        assertThat(DayViewService.closesAt(stored(MIDNIGHT.plusSeconds(2 * 3600)), DATE, cutoff("00:00"), now))
                .isEqualTo(MIDNIGHT);
    }

    @Test
    void aDayThatIsOverKeepsItsClosingInstant() {
        Instant now = MIDNIGHT.plusSeconds(12 * 3600);

        assertThat(DayViewService.closesAt(stored(MIDNIGHT), DATE, cutoff("02:00"), now)).isEqualTo(MIDNIGHT);
    }

    private static DayRecord stored(Instant closesAt) {
        return new DayRecord(DATE, closesAt, null, null, 1);
    }

    private static UserSettings cutoff(String time) {
        return new UserSettings(ZoneOffset.UTC, LocalTime.parse(time), 1, 3, true);
    }
}
