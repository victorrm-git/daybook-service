package com.daybook.identity.web;

import com.daybook.identity.ProfileService;
import com.daybook.identity.UserProfile;
import com.daybook.identity.UserSettings;
import com.daybook.shared.security.CurrentUser;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
class MeController {

    private final ProfileService profiles;

    MeController(ProfileService profiles) {
        this.profiles = profiles;
    }

    /** Returns the profile of the user. The first call creates it (lazy provisioning). */
    @GetMapping
    MeResponse me(@AuthenticationPrincipal Jwt jwt,
                  @RequestHeader(name = "X-Timezone", required = false) String timezone) {
        UserProfile profile = profiles.getOrProvision(CurrentUser.from(jwt), timezone);
        return MeResponse.from(profile, profiles.today(profile));
    }

    record SettingsResponse(
            String timezone,
            String cutoffTime,
            int correctionWindowDays,
            int recommendedTasks,
            boolean worklogEnabled) {

        static SettingsResponse from(UserSettings settings) {
            return new SettingsResponse(
                    settings.timezone().getId(),
                    settings.cutoffTime().toString(),
                    settings.correctionWindowDays(),
                    settings.recommendedTasks(),
                    settings.worklogEnabled());
        }
    }

    record MeResponse(
            String id,
            String email,
            String givenName,
            String familyName,
            String alias,
            SettingsResponse settings,
            LocalDate today,
            long version,
            Instant createdAt) {

        static MeResponse from(UserProfile profile, LocalDate today) {
            return new MeResponse(
                    profile.id(),
                    profile.email(),
                    profile.givenName(),
                    profile.familyName(),
                    profile.alias(),
                    SettingsResponse.from(profile.settings()),
                    today,
                    profile.version(),
                    profile.createdAt());
        }
    }
}
