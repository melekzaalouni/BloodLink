package tn.bloodlink.donor.access;

import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/** Bounded fixed-window limiter for a single donor-service instance. Uses the client identity resolved by ClientAddress. */
@Component
public class AuthRateLimits {
    private static final int MAX_KEYS = 20_000;
    private record Window(long expiry, int attempts) { }
    private final Map<String, Window> windows = new HashMap<>();
    private final LongSupplier clock;
    private long nextCleanup;

    public AuthRateLimits() { this(System::currentTimeMillis); }
    AuthRateLimits(LongSupplier clock) { this.clock = clock; }

    public void require(String scope, String subject, int maximum, long windowMillis) {
        if (!allow(scope, subject, maximum, windowMillis)) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Please wait and try again.");
        }
    }

    synchronized boolean allow(String scope, String subject, int maximum, long windowMillis) {
        long now = clock.getAsLong();
        if (now >= nextCleanup) {
            windows.values().removeIf(window -> window.expiry() <= now);
            nextCleanup = now + 1_000;
        }
        String key = scope + ":" + subject;
        Window window = windows.get(key);
        if (window == null && windows.size() >= MAX_KEYS) return false;
        if (window == null || now >= window.expiry()) window = new Window(now + windowMillis, 0);
        if (window.attempts() >= maximum) return false;
        windows.put(key, new Window(window.expiry(), window.attempts() + 1));
        return true;
    }
}
