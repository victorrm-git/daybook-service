package com.daybook.localauth;

import com.daybook.localauth.LocalCredentialsRepository.LocalAccount;
import com.daybook.shared.error.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Local replacement for Cognito sign-up and sign-in. Issues tokens with the same claims
 * the service reads from Cognito: sub, email, given_name, family_name, preferred_username.
 */
@RestController
@RequestMapping("/api/v1/local-auth")
@Profile("local")
class LocalAuthController {

    static final String ISSUER = "daybook-local";

    private final LocalCredentialsRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final JwtEncoder jwtEncoder;
    private final LocalAuthProperties properties;
    private final Clock clock;

    LocalAuthController(LocalCredentialsRepository accounts, PasswordEncoder passwordEncoder,
                        JwtEncoder jwtEncoder, LocalAuthProperties properties, Clock clock) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
        this.clock = clock;
    }

    record SignUpRequest(
            @NotBlank @Email String email,
            @NotBlank @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).{8,}$",
                    message = "must have 8+ characters with upper case, lower case and a number") String password,
            @NotBlank @Size(max = 50) String givenName,
            @NotBlank @Size(max = 80) String familyName,
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{3,30}$") String alias) {
    }

    record SignUpResponse(String userId) {
    }

    record SignInRequest(@NotBlank @Email String email, @NotBlank String password) {
    }

    record TokenResponse(String accessToken, String tokenType, long expiresIn) {
    }

    @PostMapping("/sign-up")
    @ResponseStatus(HttpStatus.CREATED)
    SignUpResponse signUp(@Valid @RequestBody SignUpRequest request) {
        LocalAccount account = new LocalAccount(
                UUID.randomUUID().toString(),
                request.email(),
                passwordEncoder.encode(request.password()),
                request.givenName().trim(),
                request.familyName().trim(),
                request.alias().trim());
        if (!accounts.create(account)) {
            throw ApiException.conflict("EMAIL_TAKEN", "Email already registered");
        }
        return new SignUpResponse(account.userId());
    }

    @PostMapping("/sign-in")
    TokenResponse signIn(@Valid @RequestBody SignInRequest request) {
        LocalAccount account = accounts.findByEmail(request.email())
                .filter(found -> passwordEncoder.matches(request.password(), found.passwordHash()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS",
                        "Incorrect email or password"));

        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(account.userId())
                .issuedAt(now)
                .expiresAt(now.plus(properties.tokenTtl()))
                .claim("token_use", "access")
                .claim("email", account.email())
                .claim("given_name", account.givenName())
                .claim("family_name", account.familyName())
                .claim("preferred_username", account.alias())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new TokenResponse(token, "Bearer", properties.tokenTtl().toSeconds());
    }
}
