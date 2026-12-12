package com.daybook.days;

public enum DayStatus {
    /** The day is in progress (before its closing instant). */
    OPEN,
    /** The user closed the day before the cut-off. */
    CLOSED_MANUAL,
    /** The cut-off passed without a manual close. Never stored: always derived. */
    CLOSED_AUTO,
    /** An automatically closed day that the user completed within the correction window. */
    CORRECTED
}
