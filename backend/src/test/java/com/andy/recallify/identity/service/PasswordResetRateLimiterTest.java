package com.andy.recallify.identity.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PasswordResetRateLimiterTest {
    @Test
    void limitsResetSendsByEmailAndIp() {
        PasswordResetRateLimiter emailLimiter = new PasswordResetRateLimiter();
        for (int i = 0; i < PasswordResetRateLimiter.SENDS_PER_EMAIL; i++) {
            assertThat(emailLimiter.allowSend("USER@example.com", "192.0.2." + i)).isTrue();
        }
        assertThat(emailLimiter.allowSend(" user@example.com ", "192.0.2.20")).isFalse();

        PasswordResetRateLimiter ipLimiter = new PasswordResetRateLimiter();
        for (int i = 0; i < PasswordResetRateLimiter.SENDS_PER_IP; i++) {
            assertThat(ipLimiter.allowSend("user" + i + "@example.com", "192.0.2.1")).isTrue();
        }
        assertThat(ipLimiter.allowSend("another@example.com", "192.0.2.1")).isFalse();
    }

    @Test
    void limitsVerificationByEmailAndIpIndependentlyOfSends() {
        PasswordResetRateLimiter emailLimiter = new PasswordResetRateLimiter();
        for (int i = 0; i < PasswordResetRateLimiter.VERIFICATIONS_PER_EMAIL; i++) {
            assertThat(emailLimiter.allowVerification("user@example.com", "192.0.2." + i)).isTrue();
        }
        assertThat(emailLimiter.allowVerification("user@example.com", "192.0.2.20")).isFalse();

        PasswordResetRateLimiter ipLimiter = new PasswordResetRateLimiter();
        for (int i = 0; i < PasswordResetRateLimiter.VERIFICATIONS_PER_IP; i++) {
            assertThat(ipLimiter.allowVerification("user" + i + "@example.com", "192.0.2.1")).isTrue();
        }
        assertThat(ipLimiter.allowVerification("another@example.com", "192.0.2.1")).isFalse();
    }

    @Test
    void newRequestsStillWorkWhenTheBucketLimitIsReached() {
        PasswordResetRateLimiter limiter = new PasswordResetRateLimiter();
        for (int i = 0; i < PasswordResetRateLimiter.MAX_BUCKETS / 2; i++) {
            assertThat(limiter.allowSend("user" + i + "@example.com", "192.0.2." + i)).isTrue();
        }

        assertThat(limiter.allowSend("new@example.com", "198.51.100.1")).isTrue();
    }
}
