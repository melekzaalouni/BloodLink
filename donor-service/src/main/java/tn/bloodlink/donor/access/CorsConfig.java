package tn.bloodlink.donor.access;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Lets the website (for example https://NAME.github.io) call the API from the browser.
 * Property bloodlink.access.allowed-origins (env BLOODLINK_ALLOWED_ORIGINS), comma separated, no trailing slash.
 * Empty (default) = no origin is allowed, so nothing changes until you set it.
 */
@Configuration
public class CorsConfig implements WebMvcConfigurer {
    private final String[] origins;

    public CorsConfig(@Value("${bloodlink.access.allowed-origins:}") String allowed) {
        this.origins = java.util.Arrays.stream(allowed.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toArray(String[]::new);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        if (origins.length == 0) return;
        registry.addMapping("/api/v1/**").allowedOrigins(origins)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS").allowedHeaders("Authorization", "Content-Type").maxAge(3600);
    }
}
