package com.daybook.identity;

import java.time.LocalTime;
import java.time.ZoneId;

/** Per-user settings that drive the logical day and the daily close. */
public record UserSettings(
        ZoneId timezone,
        LocalTime cutoffTime,
        int correctionWindowDays,
        int recommendedTasks,
        boolean worklogEnabled) {

    public static final LocalTime DEFAULT_CUTOFF = LocalTime.MIDNIGHT;
    public static final int DEFAULT_CORRECTION_WINDOW_DAYS = 1;
    public static final int DEFAULT_RECOMMENDED_TASKS = 3;

    public static UserSettings defaults(ZoneId timezone) {
        return new UserSettings(timezone, DEFAULT_CUTOFF, DEFAULT_CORRECTION_WINDOW_DAYS,
                DEFAULT_RECOMMENDED_TASKS, true);
    }
}
