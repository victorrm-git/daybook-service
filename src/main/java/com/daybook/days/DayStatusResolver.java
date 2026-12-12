package com.daybook.days;

import com.daybook.shared.time.LogicalDayCalculator;
import java.time.Instant;

/**
 * Derives the status of a day from what is stored and the current instant. There is no
 * scheduled job: a day becomes {@link DayStatus#CLOSED_AUTO} simply because time has passed.
 */
public final class DayStatusResolver {

    private DayStatusResolver() {
    }

    /**
     * @param record   stored day, or {@code null} if nothing was ever written for it
     * @param closesAt closing instant (from the record or computed from the current settings)
     */
    public static DayStatus resolve(DayRecord record, Instant closesAt, Instant now) {
        if (record != null && record.closedManuallyAt() != null) {
            return DayStatus.CLOSED_MANUAL;
        }
        if (record != null && record.correctedAt() != null) {
            return DayStatus.CORRECTED;
        }
        return now.isBefore(closesAt) ? DayStatus.OPEN : DayStatus.CLOSED_AUTO;
    }

    public static boolean isEditable(DayStatus status, Instant closesAt, int correctionWindowDays, Instant now) {
        return status == DayStatus.OPEN
                || now.isBefore(LogicalDayCalculator.editableUntil(closesAt, correctionWindowDays));
    }

    /** An automatically closed day that can still be completed. */
    public static boolean isPending(DayStatus status, Instant closesAt, int correctionWindowDays, Instant now) {
        return status == DayStatus.CLOSED_AUTO
                && now.isBefore(LogicalDayCalculator.editableUntil(closesAt, correctionWindowDays));
    }
}
