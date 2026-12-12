package com.daybook.habits;

import com.daybook.habits.ScheduleEntry.ScheduleType;
import java.time.DayOfWeek;
import java.util.Set;

/** Data to create or edit a habit. */
public record HabitCommand(String name, String icon, String color, ScheduleType scheduleType, Set<DayOfWeek> days) {
}
