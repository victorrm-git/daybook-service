package com.daybook.goals;

import java.util.List;
import java.util.Optional;

/** Output port for horizons, goals and reviews. */
public interface GoalsRepository {

    List<Horizon> findHorizons(String userId);

    Optional<Horizon> findHorizon(String userId, String horizonId);

    void saveHorizon(String userId, Horizon horizon);

    void deleteHorizon(String userId, String horizonId);

    List<Goal> findGoals(String userId);

    Optional<Goal> findGoal(String userId, String goalId);

    void saveGoal(String userId, Goal goal);

    /** Deletes the goal and all its reviews. */
    void deleteGoal(String userId, String goalId);

    /** Reviews of a goal, newest first. */
    List<Review> findReviews(String userId, String goalId);

    void saveReview(String userId, Review review);
}
