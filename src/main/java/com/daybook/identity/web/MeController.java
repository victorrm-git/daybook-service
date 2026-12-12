package com.daybook.identity.web;

import com.daybook.identity.ProfileService;
import com.daybook.identity.ProfileService.SettingsPatch;
import com.daybook.identity.UserProfile;
import com.daybook.identity.UserSettings;
import com.daybook.shared.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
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

    record PersonalDataRequest(
            @NotBlank @Size(max = 50) String givenName,
            @NotBlank @Size(max = 80) String familyName,
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{3,30}$") String alias) {
    }

    record SettingsRequest(
            @Size(max = 64) String timezone,
            @Pattern(regexp = "^([01]\\d|2[0-3]):[0-5]\\d$") String cutoffTime,
            @Min(0) @Max(ProfileService.MAX_CORRECTION_WINDOW_DAYS) Integer correctionWindowDays,
            @Min(1) @Max(3) Integer recommendedTasks,
            Boolean worklogEnabled) {
    }

    @PatchMapping
    MeResponse updatePersonalData(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PersonalDataRequest request) {
        UserProfile profile = profiles.updatePersonalData(CurrentUser.from(jwt), request.givenName(),
                request.familyName(), request.alias());
        return MeResponse.from(profile, profiles.today(profile));
    }

    @PatchMapping("/settings")
    MeResponse updateSettings(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody SettingsRequest request) {
        UserProfile profile = profiles.updateSettings(CurrentUser.from(jwt), new SettingsPatch(request.timezone(),
                request.cutoffTime(), request.correctionWindowDays(), request.recommendedTasks(),
                request.worklogEnabled()));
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
