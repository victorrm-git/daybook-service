package com.daybook.goals.web;

import com.daybook.goals.Goal;
import com.daybook.goals.Goal.GoalStatus;
import com.daybook.goals.Goal.Metric;
import com.daybook.goals.GoalsService;
import com.daybook.goals.GoalsService.GoalCommand;
import com.daybook.goals.GoalsService.HorizonCommand;
import com.daybook.goals.GoalsService.PendingReview;
import com.daybook.goals.GoalsService.ReviewCommand;
import com.daybook.goals.Horizon;
import com.daybook.goals.Horizon.ReviewUnit;
import com.daybook.goals.Review;
import com.daybook.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.net.URI;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Horizons, goals and reviews. The {@code Accept-Language} header picks the default horizon names. */
@RestController
@RequestMapping("/api/v1")
class GoalsController {

    private final GoalsService goals;

    GoalsController(GoalsService goals) {
        this.goals = goals;
    }

    // ---- DTOs ----------------------------------------------------------------------------------

    record ReviewEvery(@NotNull ReviewUnit unit, @Min(1) @Max(12) int amount) {
    }

    record HorizonRequest(
            @NotBlank @Size(max = 40) String name,
            @NotNull @Valid ReviewEvery reviewEvery,
            @Pattern(regexp = "^#[0-9A-Fa-f]{6}$") String color) {

        HorizonCommand toCommand() {
            return new HorizonCommand(name, reviewEvery.unit(), reviewEvery.amount(), color);
        }
    }

    record HorizonResponse(String id, String name, ReviewEvery reviewEvery, String color, int order,
                           LocalDate nextReviewOn, long goalCount, long version) {

        static HorizonResponse from(Horizon horizon, long goalCount) {
            return new HorizonResponse(horizon.id(), horizon.name(),
                    new ReviewEvery(horizon.reviewUnit(), horizon.reviewAmount()), horizon.color(), horizon.order(),
                    horizon.nextReviewOn(), goalCount, horizon.version());
        }
    }

    record OrderRequest(@NotEmpty List<@NotBlank String> ids) {
    }

    record MetricDto(@NotBlank @Size(max = 20) String unit, @Positive double target, @DecimalMin("0") double current) {

        Metric toMetric() {
            return new Metric(unit.strip(), target, current);
        }

        static MetricDto from(Metric metric) {
            return metric == null ? null : new MetricDto(metric.unit(), metric.target(), metric.current());
        }
    }

    record GoalRequest(
            @NotBlank @Size(max = 100) String title,
            @Size(max = 2000) String description,
            @NotBlank String horizonId,
            LocalDate targetDate,
            @Valid MetricDto metric,
            Long version) {

        GoalCommand toCommand() {
            return new GoalCommand(title, description, horizonId, targetDate,
                    metric == null ? null : metric.toMetric());
        }
    }

    record LastReview(LocalDate date, int progress, Integer rating) {
    }

    record GoalResponse(String id, String title, String description, String horizonId, LocalDate targetDate,
                        String status, MetricDto metric, int progress, LastReview lastReview, long version,
                        Instant createdAt) {

        static GoalResponse from(Goal goal) {
            LastReview last = goal.lastReviewOn() == null
                    ? null
                    : new LastReview(goal.lastReviewOn(), goal.progress(), goal.lastRating());
            return new GoalResponse(goal.id(), goal.title(), goal.description(), goal.horizonId(), goal.targetDate(),
                    goal.status().name(), MetricDto.from(goal.metric()), goal.progress(), last, goal.version(),
                    goal.createdAt());
        }
    }

    record StatusRequest(@NotNull GoalStatus status) {
    }

    record ReviewRequest(@Min(0) @Max(100) Integer progress, @DecimalMin("0") Double metricValue,
                         @Min(1) @Max(5) Integer rating, @Size(max = 2000) String note) {
    }

    record ReviewResponse(String goalId, LocalDate date, int progress, Double metricValue, Integer rating,
                          String note) {

        static ReviewResponse from(Review review) {
            return new ReviewResponse(review.goalId(), review.date(), review.progress(), review.metricValue(),
                    review.rating(), review.note());
        }
    }

    record PendingGoal(String id, String title, int progress) {
    }

    record PendingReviewResponse(String horizonId, String horizonName, LocalDate dueOn, List<PendingGoal> goals) {

        static PendingReviewResponse from(PendingReview pending) {
            return new PendingReviewResponse(pending.horizon().id(), pending.horizon().name(),
                    pending.horizon().nextReviewOn(),
                    pending.goals().stream().map(goal -> new PendingGoal(goal.id(), goal.title(), goal.progress()))
                            .toList());
        }
    }

    record ItemsResponse<T>(List<T> items) {
    }

    // ---- Horizons ------------------------------------------------------------------------------

    @GetMapping("/horizons")
    ItemsResponse<HorizonResponse> horizons(@AuthenticationPrincipal Jwt jwt, Locale locale) {
        CurrentUser user = CurrentUser.from(jwt);
        return new ItemsResponse<>(withCounts(user, goals.horizons(user, locale)));
    }

    @PostMapping("/horizons")
    ResponseEntity<HorizonResponse> createHorizon(@AuthenticationPrincipal Jwt jwt, Locale locale,
                                                  @Valid @RequestBody HorizonRequest request) {
        Horizon horizon = goals.createHorizon(CurrentUser.from(jwt), request.toCommand(), locale);
        return ResponseEntity.created(URI.create("/api/v1/horizons/" + horizon.id()))
                .body(HorizonResponse.from(horizon, 0));
    }

    @PutMapping("/horizons/{horizonId}")
    HorizonResponse updateHorizon(@AuthenticationPrincipal Jwt jwt, @PathVariable String horizonId,
                                  @Valid @RequestBody HorizonRequest request) {
        CurrentUser user = CurrentUser.from(jwt);
        Horizon horizon = goals.updateHorizon(user, horizonId, request.toCommand());
        return HorizonResponse.from(horizon, goals.goals(user, horizonId, null).size());
    }

    @DeleteMapping("/horizons/{horizonId}")
    ResponseEntity<Void> deleteHorizon(@AuthenticationPrincipal Jwt jwt, @PathVariable String horizonId) {
        goals.deleteHorizon(CurrentUser.from(jwt), horizonId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/horizons/order")
    ItemsResponse<HorizonResponse> reorder(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody OrderRequest request) {
        CurrentUser user = CurrentUser.from(jwt);
        return new ItemsResponse<>(withCounts(user, goals.reorderHorizons(user, request.ids())));
    }

    // ---- Goals ---------------------------------------------------------------------------------

    @GetMapping("/goals")
    ItemsResponse<GoalResponse> list(@AuthenticationPrincipal Jwt jwt,
                                     @RequestParam(required = false) String horizonId,
                                     @RequestParam(required = false) GoalStatus status) {
        return new ItemsResponse<>(goals.goals(CurrentUser.from(jwt), horizonId, status).stream()
                .map(GoalResponse::from).toList());
    }

    @PostMapping("/goals")
    ResponseEntity<GoalResponse> create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody GoalRequest request) {
        Goal goal = goals.createGoal(CurrentUser.from(jwt), request.toCommand());
        return ResponseEntity.created(URI.create("/api/v1/goals/" + goal.id())).body(GoalResponse.from(goal));
    }

    @GetMapping("/goals/{goalId}")
    GoalResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable String goalId) {
        return GoalResponse.from(goals.goal(CurrentUser.from(jwt), goalId));
    }

    @PutMapping("/goals/{goalId}")
    GoalResponse update(@AuthenticationPrincipal Jwt jwt, @PathVariable String goalId,
                        @Valid @RequestBody GoalRequest request) {
        return GoalResponse.from(goals.updateGoal(CurrentUser.from(jwt), goalId, request.toCommand(), request.version()));
    }

    @PatchMapping("/goals/{goalId}/status")
    GoalResponse changeStatus(@AuthenticationPrincipal Jwt jwt, @PathVariable String goalId,
                              @Valid @RequestBody StatusRequest request) {
        return GoalResponse.from(goals.changeStatus(CurrentUser.from(jwt), goalId, request.status()));
    }

    @DeleteMapping("/goals/{goalId}")
    ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt jwt, @PathVariable String goalId) {
        goals.deleteGoal(CurrentUser.from(jwt), goalId);
        return ResponseEntity.noContent().build();
    }

    // ---- Reviews -------------------------------------------------------------------------------

    @GetMapping("/goals/{goalId}/reviews")
    ItemsResponse<ReviewResponse> reviews(@AuthenticationPrincipal Jwt jwt, @PathVariable String goalId) {
        return new ItemsResponse<>(goals.reviews(CurrentUser.from(jwt), goalId).stream()
                .map(ReviewResponse::from).toList());
    }

    @PostMapping("/goals/{goalId}/reviews")
    ResponseEntity<ReviewResponse> review(@AuthenticationPrincipal Jwt jwt, @PathVariable String goalId,
                                          @Valid @RequestBody ReviewRequest request) {
        Review review = goals.review(CurrentUser.from(jwt), goalId,
                new ReviewCommand(request.progress(), request.metricValue(), request.rating(), request.note()));
        return ResponseEntity.created(URI.create("/api/v1/goals/" + goalId + "/reviews"))
                .body(ReviewResponse.from(review));
    }

    @GetMapping("/reviews/pending")
    ItemsResponse<PendingReviewResponse> pending(@AuthenticationPrincipal Jwt jwt, Locale locale) {
        return new ItemsResponse<>(goals.pendingReviews(CurrentUser.from(jwt), locale).stream()
                .map(PendingReviewResponse::from).toList());
    }

    private List<HorizonResponse> withCounts(CurrentUser user, List<Horizon> horizons) {
        Map<String, Long> counts = goals.goals(user, null, GoalStatus.ACTIVE).stream()
                .collect(Collectors.groupingBy(Goal::horizonId, Collectors.counting()));
        return horizons.stream()
                .map(horizon -> HorizonResponse.from(horizon, counts.getOrDefault(horizon.id(), 0L)))
                .toList();
    }
}
