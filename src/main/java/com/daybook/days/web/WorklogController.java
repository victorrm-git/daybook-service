package com.daybook.days.web;

import com.daybook.days.DayViewService;
import com.daybook.days.DayViewService.WorklogEntry;
import com.daybook.shared.security.CurrentUser;
import java.time.LocalDate;
import java.util.List;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** "Done & learned" history. Entries are written with PUT /api/v1/days/{date}/worklog. */
@RestController
@RequestMapping("/api/v1/worklog")
class WorklogController {

    private final DayViewService dayViews;

    WorklogController(DayViewService dayViews) {
        this.dayViews = dayViews;
    }

    record ItemsResponse<T>(List<T> items) {
    }

    @GetMapping
    ItemsResponse<WorklogEntry> list(@AuthenticationPrincipal Jwt jwt,
                                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return new ItemsResponse<>(dayViews.worklog(CurrentUser.from(jwt), from, to));
    }
}
