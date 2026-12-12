package com.daybook.days.web;

import com.daybook.days.DayView;
import com.daybook.days.DayView.PendingDay;
import com.daybook.days.DayViewService;
import com.daybook.shared.security.CurrentUser;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/days")
class DaysController {

    private final DayViewService dayViews;

    DaysController(DayViewService dayViews) {
        this.dayViews = dayViews;
    }

    @GetMapping("/today")
    DayView today(@AuthenticationPrincipal Jwt jwt) {
        return dayViews.today(CurrentUser.from(jwt));
    }

    @GetMapping("/pending")
    ItemsResponse<PendingDay> pending(@AuthenticationPrincipal Jwt jwt) {
        return new ItemsResponse<>(dayViews.pending(CurrentUser.from(jwt)));
    }

    record ItemsResponse<T>(List<T> items) {
    }
}
