package com.daybook.shared.security;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Authenticated user taken from the access token. The id is the {@code sub} claim and is
 * never read from the URL or the request body.
 */
public record CurrentUser(String id, String email, String givenName, String familyName, String alias) {

    public static CurrentUser from(Jwt jwt) {
        return new CurrentUser(
                jwt.getSubject(),
                jwt.getClaimAsString("email"),
                jwt.getClaimAsString("given_name"),
                jwt.getClaimAsString("family_name"),
                jwt.getClaimAsString("preferred_username"));
    }
}
