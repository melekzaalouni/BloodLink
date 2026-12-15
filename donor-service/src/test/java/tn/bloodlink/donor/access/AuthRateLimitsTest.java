package tn.bloodlink.donor.access;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuthRateLimitsTest {
    @Test void count_and_expiry_are_separate_for_different_keys() {
        AtomicLong time = new AtomicLong(1_000);
        AuthRateLimits limits = new AuthRateLimits(time::get);
        assertTrue(limits.allow("login", "a", 2, 1_000));
        assertTrue(limits.allow("login", "a", 2, 1_000));
        assertFalse(limits.allow("login", "a", 2, 1_000));
        assertTrue(limits.allow("login", "b", 2, 1_000));
        assertTrue(limits.allow("reset", "a", 2, 1_000));
        time.set(2_000);
        assertTrue(limits.allow("login", "a", 2, 1_000));
    }
}
