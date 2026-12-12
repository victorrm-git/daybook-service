package com.daybook.identity;

import com.daybook.shared.security.CurrentUser;
import com.daybook.shared.time.LogicalDayCalculator;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;

/** Public API of the identity module: profile look-up and lazy provisioning. */
@Service
public class ProfileService {

    private final UserProfileRepository repository;
    private final Clock clock;

    ProfileService(UserProfileRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /**
     * Returns the profile of the user, creating it with default settings on the first call.
     *
     * @param requestedTimezone IANA time zone sent by the browser (X-Timezone); may be null
     */
    public UserProfile getOrProvision(CurrentUser user, String requestedTimezone) {
        return repository.findById(user.id()).orElseGet(() -> provision(user, requestedTimezone));
    }

    /** Logical day of the user right now. */
    public LocalDate today(UserProfile profile) {
        UserSettings settings = profile.settings();
        return LogicalDayCalculator.logicalDate(clock.instant(), settings.timezone(), settings.cutoffTime());
    }

    private UserProfile provision(CurrentUser user, String requestedTimezone) {
        Instant now = clock.instant();
        UserSettings settings = UserSettings.defaults(parseZone(requestedTimezone));
        LocalDate createdOn = LogicalDayCalculator.logicalDate(now, settings.timezone(), settings.cutoffTime());
        UserProfile profile = new UserProfile(
                user.id(),
                user.email(),
                user.givenName(),
                user.familyName(),
                user.alias(),
                settings,
                createdOn,
                1,
                now,
                now);
        if (repository.createIfAbsent(profile)) {
            return profile;
        }
        // Another request created it concurrently.
        return repository.findById(user.id()).orElseThrow();
    }

    private static ZoneId parseZone(String timezone) {
        if (timezone == null || timezone.isBlank()) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(timezone.trim());
        } catch (DateTimeException invalid) {
            return ZoneOffset.UTC;
        }
    }
}
