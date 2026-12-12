package com.daybook.identity;

import com.daybook.shared.error.ApiException;
import com.daybook.shared.security.CurrentUser;
import com.daybook.shared.time.LogicalDayCalculator;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.springframework.http.HttpStatus;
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

    /** Fields of the settings to change; null means "keep the current value". */
    public record SettingsPatch(String timezone, String cutoffTime, Integer correctionWindowDays,
                                Integer recommendedTasks, Boolean worklogEnabled) {
    }

    public static final int MAX_CORRECTION_WINDOW_DAYS = 7;

    public UserProfile updatePersonalData(CurrentUser user, String givenName, String familyName, String alias) {
        UserProfile current = getOrProvision(user, null);
        UserProfile updated = new UserProfile(current.id(), current.email(), givenName.strip(), familyName.strip(),
                alias.strip(), current.settings(), current.createdOn(), current.version() + 1, current.createdAt(),
                clock.instant());
        return save(updated);
    }

    /**
     * Changes the settings. Time zone and cut-off changes apply at once (handling the day in
     * progress is out of the MVP scope).
     */
    public UserProfile updateSettings(CurrentUser user, SettingsPatch patch) {
        UserProfile current = getOrProvision(user, null);
        UserSettings settings = current.settings();
        UserSettings updatedSettings = new UserSettings(
                patch.timezone() != null ? zone(patch.timezone()) : settings.timezone(),
                patch.cutoffTime() != null ? cutoff(patch.cutoffTime()) : settings.cutoffTime(),
                patch.correctionWindowDays() != null ? patch.correctionWindowDays() : settings.correctionWindowDays(),
                patch.recommendedTasks() != null ? patch.recommendedTasks() : settings.recommendedTasks(),
                patch.worklogEnabled() != null ? patch.worklogEnabled() : settings.worklogEnabled());
        UserProfile updated = new UserProfile(current.id(), current.email(), current.givenName(), current.familyName(),
                current.alias(), updatedSettings, current.createdOn(), current.version() + 1, current.createdAt(),
                clock.instant());
        return save(updated);
    }

    private UserProfile save(UserProfile profile) {
        if (!repository.update(profile)) {
            throw ApiException.conflict("CONCURRENT_MODIFICATION", "The profile was modified by another request");
        }
        return profile;
    }

    private static ZoneId zone(String timezone) {
        try {
            return ZoneId.of(timezone.trim());
        } catch (DateTimeException invalid) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Unknown time zone: " + timezone);
        }
    }

    private static LocalTime cutoff(String value) {
        try {
            return LocalTime.parse(value.trim()).withSecond(0).withNano(0);
        } catch (DateTimeException invalid) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "The cut-off time must be HH:mm");
        }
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
