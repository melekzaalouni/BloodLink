package tn.bloodlink.api_gateway;

import java.net.URI;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

@Configuration
class GatewayCorsConfiguration {
    @Bean
    CorsWebFilter apiCors(@Value("${BLOODLINK_ACCESS_ALLOWED_ORIGINS:http://localhost:5173,http://127.0.0.1:5173}") String allowed) {
        List<String> origins = Arrays.stream(allowed.split(","))
                .map(String::strip).filter(origin -> !origin.isBlank()).map(GatewayCorsConfiguration::exactOrigin).distinct().toList();
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "HEAD", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/v1/**", config);
        return new CorsWebFilter(source);
    }

    private static String exactOrigin(String origin) {
        URI uri = URI.create(origin);
        if (uri.getHost() == null || !("https".equals(uri.getScheme()) || "http".equals(uri.getScheme()))
                || !uri.getRawPath().isEmpty() || uri.getRawQuery() != null || uri.getRawFragment() != null || uri.getRawUserInfo() != null) {
            throw new IllegalArgumentException("Invalid CORS origin: use an exact HTTP(S) origin without a path or trailing slash");
        }
        return origin;
    }
}
