package tn.bloodlink.donor.access;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.server.ResponseStatusException;

/** Pace sequential failed logins without ever rejecting a valid password on account history alone. */
@Component
class LoginBackoff {
    private static final int MAX_KEYS = 20_000;
    private static final long FORGET_AFTER = 60_000;
    private final Map<String, Failures> history = new HashMap<>();
    private final Semaphore delayed = new Semaphore(256);
    private final LongSupplier clock;
    private long nextCleanup = Long.MIN_VALUE;

    private record Failures(long expiresAt, int count) { }

    LoginBackoff() { this(() -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime())); }
    LoginBackoff(LongSupplier clock) { this.clock = clock; }

    synchronized long recordFailure(String account) {
        long now = clock.getAsLong();
        if (now >= nextCleanup) {
            history.values().removeIf(entry -> now >= entry.expiresAt());
            nextCleanup = now + 1_000;
        }
        Failures previous = history.get(account);
        if (previous == null && history.size() >= MAX_KEYS) return 250;
        int count = previous == null || now >= previous.expiresAt() ? 1 : Math.min(previous.count() + 1, 7);
        history.put(account, new Failures(now + FORGET_AFTER, count));
        return count <= 3 ? 0 : 250L << (count - 4);
    }

    synchronized void clear(String account) { history.remove(account); }

    Object reject(String account, ResponseStatusException error) {
        long delay = recordFailure(account);
        // Keep waiting requests bounded. The per-client attempt limit still applies when full.
        if (delay == 0 || !delayed.tryAcquire()) throw error;
        var response = new DeferredResult<AccessController.LoginResponse>(5_000L, error);
        CompletableFuture.delayedExecutor(delay, TimeUnit.MILLISECONDS).execute(() -> {
            try {
                response.setErrorResult(error);
            } finally {
                delayed.release();
            }
        });
        return response;
    }
}
