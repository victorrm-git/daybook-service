package com.daybook.worklog;

import java.time.Instant;
import java.time.LocalDate;

/** Output port for worklog writes. */
public interface WorklogRepository {

    void save(String userId, LocalDate date, Worklog worklog, Instant now);
}
