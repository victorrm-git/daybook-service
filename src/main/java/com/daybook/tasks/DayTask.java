package com.daybook.tasks;

/**
 * One of the (up to three) main tasks of a day.
 *
 * @param lateDefined created during the day instead of in the previous night's close
 */
public record DayTask(int position, String title, boolean completed, boolean lateDefined) {
}
