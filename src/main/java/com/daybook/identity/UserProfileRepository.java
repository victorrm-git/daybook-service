package com.daybook.identity;

import java.util.Optional;

/** Output port for profile persistence. */
public interface UserProfileRepository {

    Optional<UserProfile> findById(String userId);

    /** Stores the profile only if it does not exist yet. Returns {@code false} if it already existed. */
    boolean createIfAbsent(UserProfile profile);

    /**
     * Replaces the stored profile if its version is {@code profile.version() - 1}.
     *
     * @return {@code false} on a concurrent modification
     */
    boolean update(UserProfile profile);
}
