package com.daybook.goals;

import com.daybook.goals.Goal.GoalStatus;
import com.daybook.goals.Goal.Metric;
import com.daybook.goals.Horizon.ReviewUnit;
import com.daybook.identity.ProfileService;
import com.daybook.identity.UserProfile;
import com.daybook.shared.error.ApiException;
import com.daybook.shared.security.CurrentUser;
import com.github.f4b6a3.ulid.UlidCreator;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Public API of the goals module: horizons, goals and periodic reviews. */
@Service
public class GoalsService {

    public record HorizonCommand(String name, ReviewUnit reviewUnit, int reviewAmount, String color) {
    }

    public record GoalCommand(String title, String description, String horizonId, LocalDate targetDate,
                              Metric metric) {
    }

    public record ReviewCommand(Integer progress, Double metricValue, Integer rating, String note) {
    }

    /** Horizon whose review is due, with the goals that still need review. */
    public record PendingReview(Horizon horizon, List<Goal> goals) {
    }

    private final GoalsRepository repository;
    private final ProfileService profiles;
    private final Clock clock;

    GoalsService(GoalsRepository repository, ProfileService profiles, Clock clock) {
        this.repository = repository;
        this.profiles = profiles;
        this.clock = clock;
    }

    // ---- Horizons ------------------------------------------------------------------------------

    /** Horizons ordered by the user's order. Creates the default ones the first time. */
    public List<Horizon> horizons(CurrentUser user, Locale locale) {
        List<Horizon> horizons = repository.findHorizons(user.id());
        if (horizons.isEmpty()) {
            horizons = createDefaults(user, locale);
        }
        return horizons.stream().sorted(Comparator.comparingInt(Horizon::order)).toList();
    }

    public Horizon createHorizon(CurrentUser user, HorizonCommand command, Locale locale) {
        List<Horizon> existing = horizons(user, locale);
        String name = normalize(command.name());
        ensureHorizonNameAvailable(existing, name, null);
        int order = existing.stream().mapToInt(Horizon::order).max().orElse(0) + 1;
        Horizon horizon = new Horizon(newId(), name, command.reviewUnit(), command.reviewAmount(),
                blankToNull(command.color()), order, today(user), null, 1);
        repository.saveHorizon(user.id(), horizon);
        return horizon;
    }

    public Horizon updateHorizon(CurrentUser user, String horizonId, HorizonCommand command) {
        Horizon current = findHorizon(user, horizonId);
        String name = normalize(command.name());
        ensureHorizonNameAvailable(repository.findHorizons(user.id()), name, horizonId);
        Horizon updated = new Horizon(current.id(), name, command.reviewUnit(), command.reviewAmount(),
                blankToNull(command.color()), current.order(), current.createdOn(), current.lastReviewedOn(),
                current.version() + 1);
        repository.saveHorizon(user.id(), updated);
        return updated;
    }

    public void deleteHorizon(CurrentUser user, String horizonId) {
        findHorizon(user, horizonId);
        if (repository.findHorizons(user.id()).size() <= 1) {
            throw ApiException.conflict("LAST_HORIZON", "You need at least one horizon");
        }
        boolean inUse = repository.findGoals(user.id()).stream().anyMatch(goal -> goal.horizonId().equals(horizonId));
        if (inUse) {
            throw ApiException.conflict("HORIZON_IN_USE", "Move or delete the goals of this horizon first");
        }
        repository.deleteHorizon(user.id(), horizonId);
    }

    /** Sets the order of all horizons; {@code ids} must contain every horizon exactly once. */
    public List<Horizon> reorderHorizons(CurrentUser user, List<String> ids) {
        Map<String, Horizon> byId = repository.findHorizons(user.id()).stream()
                .collect(Collectors.toMap(Horizon::id, Function.identity()));
        if (ids.size() != byId.size() || !byId.keySet().containsAll(ids)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "The list must contain every horizon once");
        }
        List<Horizon> reordered = new ArrayList<>();
        for (int index = 0; index < ids.size(); index++) {
            Horizon horizon = byId.get(ids.get(index));
            Horizon updated = new Horizon(horizon.id(), horizon.name(), horizon.reviewUnit(), horizon.reviewAmount(),
                    horizon.color(), index + 1, horizon.createdOn(), horizon.lastReviewedOn(), horizon.version() + 1);
            repository.saveHorizon(user.id(), updated);
            reordered.add(updated);
        }
        return reordered;
    }

    // ---- Goals ---------------------------------------------------------------------------------

    public List<Goal> goals(CurrentUser user, String horizonId, GoalStatus status) {
        return repository.findGoals(user.id()).stream()
                .filter(goal -> horizonId == null || goal.horizonId().equals(horizonId))
                .filter(goal -> status == null || goal.status() == status)
                .sorted(Comparator.comparing(Goal::createdAt))
                .toList();
    }

    public Goal goal(CurrentUser user, String goalId) {
        return repository.findGoal(user.id(), goalId).orElseThrow(() -> ApiException.notFound("Goal not found"));
    }

    public Goal createGoal(CurrentUser user, GoalCommand command) {
        findHorizon(user, command.horizonId());
        validateTargetDate(user, command.targetDate());
        Goal goal = new Goal(newId(), normalize(command.title()), blankToNull(command.description()),
                command.horizonId(), command.targetDate(), GoalStatus.ACTIVE, command.metric(), 0, null, null, 1,
                clock.instant());
        repository.saveGoal(user.id(), goal);
        return goal;
    }

    public Goal updateGoal(CurrentUser user, String goalId, GoalCommand command, Long expectedVersion) {
        Goal current = goal(user, goalId);
        checkVersion(current.version(), expectedVersion);
        findHorizon(user, command.horizonId());
        if (!Objects.equals(current.targetDate(), command.targetDate())) {
            validateTargetDate(user, command.targetDate());
        }
        Goal updated = new Goal(current.id(), normalize(command.title()), blankToNull(command.description()),
                command.horizonId(), command.targetDate(), current.status(), command.metric(), current.lastProgress(),
                current.lastReviewOn(), current.lastRating(), current.version() + 1, current.createdAt());
        repository.saveGoal(user.id(), updated);
        return updated;
    }

    public Goal changeStatus(CurrentUser user, String goalId, GoalStatus status) {
        Goal current = goal(user, goalId);
        if (current.status() == status) {
            return current;
        }
        Goal updated = new Goal(current.id(), current.title(), current.description(), current.horizonId(),
                current.targetDate(), status, current.metric(), current.lastProgress(), current.lastReviewOn(),
                current.lastRating(), current.version() + 1, current.createdAt());
        repository.saveGoal(user.id(), updated);
        return updated;
    }

    public void deleteGoal(CurrentUser user, String goalId) {
        goal(user, goalId);
        repository.deleteGoal(user.id(), goalId);
    }

    // ---- Reviews -------------------------------------------------------------------------------

    public List<Review> reviews(CurrentUser user, String goalId) {
        goal(user, goalId);
        return repository.findReviews(user.id(), goalId);
    }

    /**
     * Records the review of a goal today. When every active goal of a due horizon has been
     * reviewed, the horizon's period restarts from today.
     */
    public Review review(CurrentUser user, String goalId, ReviewCommand command) {
        Goal goal = goal(user, goalId);
        if (goal.status() != GoalStatus.ACTIVE) {
            throw ApiException.conflict("GOAL_NOT_ACTIVE", "Only active goals can be reviewed");
        }
        Metric metric = goal.metric();
        if (command.metricValue() != null && metric != null) {
            metric = new Metric(metric.unit(), metric.target(), command.metricValue());
        }
        Integer progress = command.progress();
        if (progress == null && metric == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Progress is required for goals without a metric");
        }
        LocalDate today = today(user);
        Goal reviewed = new Goal(goal.id(), goal.title(), goal.description(), goal.horizonId(), goal.targetDate(),
                goal.status(), metric, progress != null ? progress : goal.lastProgress(), today, command.rating(),
                goal.version() + 1, goal.createdAt());
        // Store the effective progress (from the metric when there is one) as the last progress.
        Goal updated = new Goal(reviewed.id(), reviewed.title(), reviewed.description(), reviewed.horizonId(),
                reviewed.targetDate(), reviewed.status(), reviewed.metric(), reviewed.progress(), today,
                command.rating(), reviewed.version(), reviewed.createdAt());

        Review review = new Review(goal.id(), today, updated.progress(),
                metric != null ? metric.current() : null, command.rating(), blankToNull(command.note()),
                clock.instant());
        repository.saveReview(user.id(), review);
        repository.saveGoal(user.id(), updated);
        completeHorizonReviewIfDone(user, updated.horizonId(), today);
        return review;
    }

    /** Due horizons with the active goals that still need review, in the user's order. */
    public List<PendingReview> pendingReviews(CurrentUser user, Locale locale) {
        LocalDate today = today(user);
        List<Goal> goals = repository.findGoals(user.id());
        return horizons(user, locale).stream()
                .filter(horizon -> horizon.isDue(today))
                .map(horizon -> new PendingReview(horizon, goals.stream()
                        .filter(goal -> goal.horizonId().equals(horizon.id()))
                        .filter(horizon::needsReview)
                        .toList()))
                .filter(pending -> !pending.goals().isEmpty())
                .toList();
    }

    public LocalDate today(CurrentUser user) {
        UserProfile profile = profiles.getOrProvision(user, null);
        return profiles.today(profile);
    }

    // ---- Helpers -------------------------------------------------------------------------------

    private void completeHorizonReviewIfDone(CurrentUser user, String horizonId, LocalDate today) {
        Horizon horizon = findHorizon(user, horizonId);
        if (!horizon.isDue(today)) {
            return;
        }
        boolean allReviewed = repository.findGoals(user.id()).stream()
                .filter(goal -> goal.horizonId().equals(horizonId))
                .noneMatch(horizon::needsReview);
        if (allReviewed) {
            repository.saveHorizon(user.id(), horizon.withLastReviewedOn(today));
        }
    }

    private List<Horizon> createDefaults(CurrentUser user, Locale locale) {
        boolean spanish = locale != null && "es".equals(locale.getLanguage());
        LocalDate createdOn = profiles.getOrProvision(user, null).createdOn();
        List<Horizon> defaults = List.of(
                new Horizon(newId(), spanish ? "Corto plazo" : "Short term", ReviewUnit.WEEK, 1, "#1E88E5", 1,
                        createdOn, null, 1),
                new Horizon(newId(), spanish ? "Medio plazo" : "Medium term", ReviewUnit.MONTH, 1, "#43A047", 2,
                        createdOn, null, 1),
                new Horizon(newId(), spanish ? "Largo plazo" : "Long term", ReviewUnit.MONTH, 3, "#8E24AA", 3,
                        createdOn, null, 1));
        defaults.forEach(horizon -> repository.saveHorizon(user.id(), horizon));
        return defaults;
    }

    private Horizon findHorizon(CurrentUser user, String horizonId) {
        return repository.findHorizon(user.id(), horizonId)
                .orElseThrow(() -> ApiException.notFound("Horizon not found"));
    }

    private void validateTargetDate(CurrentUser user, LocalDate targetDate) {
        if (targetDate != null && targetDate.isBefore(today(user))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "The target date cannot be in the past");
        }
    }

    private static void ensureHorizonNameAvailable(List<Horizon> horizons, String name, String excludedId) {
        boolean taken = horizons.stream()
                .filter(horizon -> !horizon.id().equals(excludedId))
                .anyMatch(horizon -> horizon.name().equalsIgnoreCase(name));
        if (taken) {
            throw ApiException.conflict("HORIZON_NAME_TAKEN", "A horizon with this name already exists");
        }
    }

    private static void checkVersion(long current, Long expected) {
        if (expected != null && current != expected) {
            throw ApiException.conflict("CONCURRENT_MODIFICATION", "The goal was modified by another request");
        }
    }

    private static String newId() {
        return UlidCreator.getMonotonicUlid().toString();
    }

    private static String normalize(String value) {
        return value.strip().replaceAll("\\s+", " ");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
