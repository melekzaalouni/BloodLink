package tn.bloodlink.donor.access;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LoginBackoffTest {
    @Test void failuresProgressToACapAndClearOnSuccessOrExpiry() {
        var clock = new AtomicLong();
        var backoff = new LoginBackoff(clock::get);
        String account = "DONOR:test@example.test";
        for (long delay : new long[] {0, 0, 0, 250, 500, 1_000, 2_000, 2_000}) {
            assertThat(backoff.recordFailure(account)).isEqualTo(delay);
        }
        assertThat(backoff.recordFailure("DONOR:other@example.test")).isZero();
        clock.set(60_001);
        assertThat(backoff.recordFailure(account)).isZero();
        backoff.recordFailure(account);
        backoff.recordFailure(account);
        backoff.clear(account);
        assertThat(backoff.recordFailure(account)).isZero();
    }
}
