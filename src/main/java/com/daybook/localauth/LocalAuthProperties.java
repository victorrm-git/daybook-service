package com.daybook.localauth;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param secret   HMAC key used to sign local tokens (at least 32 characters)
 * @param tokenTtl lifetime of the issued access tokens
 */
@ConfigurationProperties("daybook.local-auth")
public record LocalAuthProperties(String secret, Duration tokenTtl) {

    public LocalAuthProperties {
        if (tokenTtl == null) {
            tokenTtl = Duration.ofHours(12);
        }
    }
}
