package com.company.cms.auth;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginRateLimiterTest {

    @Test
    void locksPairAfterThresholdAndClearsOnSuccess() {
        LoginRateLimiter limiter = new LoginRateLimiter(3, 5, 10);

        limiter.onFailure("admin", "10.0.0.1");
        limiter.onFailure("admin", "10.0.0.1");
        assertTrue(limiter.lockedFor("admin", "10.0.0.1").isEmpty());

        limiter.onFailure("admin", "10.0.0.1");
        assertTrue(limiter.lockedFor("admin", "10.0.0.1").isPresent());
        assertTrue(limiter.lockedFor("other", "10.0.0.2").isEmpty());

        limiter.onSuccess("admin", "10.0.0.1");
        assertTrue(limiter.lockedFor("admin", "10.0.0.1").isEmpty());
    }

    @Test
    void locksIpAcrossRotatingUsernames() {
        // maxFailures=5 -> maxIpFailures = max(20, 20) = 20
        LoginRateLimiter limiter = new LoginRateLimiter(5, 5, 10);
        for (int i = 0; i < 20; i++) {
            limiter.onFailure("user-" + i, "192.168.1.99");
        }
        assertTrue(limiter.lockedFor("brand-new-user", "192.168.1.99").isPresent());
        assertTrue(limiter.lockedFor("brand-new-user", "192.168.1.100").isEmpty());
    }

    @Test
    void locksAccountAcrossRotatingIps() {
        // maxFailures=5 -> maxAccountFailures = max(15, 15) = 15
        LoginRateLimiter limiter = new LoginRateLimiter(5, 5, 10);
        for (int i = 0; i < 15; i++) {
            limiter.onFailure("TargetAdmin", "10.1.0." + i);
        }
        assertTrue(limiter.lockedFor("targetadmin", "10.2.0.1").isPresent());
        assertFalse(limiter.lockedFor("another", "10.2.0.1").isPresent());

        limiter.onSuccess("targetadmin", "10.2.0.1");
        assertTrue(limiter.lockedFor("targetadmin", "10.2.0.1").isEmpty());
    }
}
