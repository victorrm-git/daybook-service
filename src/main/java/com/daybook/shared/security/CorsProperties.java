package com.daybook.shared.security;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Origins allowed to call the API from a browser (the SPA). */
@ConfigurationProperties("daybook.cors")
public record CorsProperties(List<String> allowedOrigins) {
}
