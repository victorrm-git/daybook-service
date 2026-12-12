package com.daybook.worklog;

import java.time.LocalDate;
import java.util.Optional;

/** Public read API of the worklog module. */
public interface WorklogQueries {

    Optional<Worklog> find(String userId, LocalDate date);
}
