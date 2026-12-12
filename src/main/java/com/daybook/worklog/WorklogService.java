package com.daybook.worklog;

import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;

/** Public write API of the worklog module. */
@Service
public class WorklogService {

    public static final int MAX_LENGTH = 5000;

    private final WorklogRepository repository;
    private final Clock clock;

    WorklogService(WorklogRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** Creates or replaces the entry of {@code date}. The caller checks that the day is editable. */
    public Worklog save(String userId, LocalDate date, String done, String learned) {
        Worklog worklog = new Worklog(trimToEmpty(done), trimToEmpty(learned));
        repository.save(userId, date, worklog, clock.instant());
        return worklog;
    }

    private static String trimToEmpty(String value) {
        return value == null ? "" : value.strip();
    }
}
