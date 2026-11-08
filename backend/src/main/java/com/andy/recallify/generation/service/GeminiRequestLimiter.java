package com.andy.recallify.generation.service;

import com.andy.recallify.generation.api.GeminiRequestLimitExceededException;
import com.andy.recallify.generation.api.GenerationDisabledException;
import com.andy.recallify.identity.api.IdentityUserLookup;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneOffset;

/** Monthly quota in generations: one unit per user request, regardless of provider calls. */
@Service
public class GeminiRequestLimiter {
    public static final int MONTHLY_LIMIT = 60;
    private final IdentityUserLookup users;

    /** Kill switch: GENERATION_ENABLED=false rejects every generation before it is charged. */
    @Value("${generation.enabled:true}")
    private boolean enabled = true;

    public GeminiRequestLimiter(IdentityUserLookup users) {
        this.users = users;
    }

    /** Charges one unit; the unit is never given back, even if the generation fails. */
    public void recordRequest(String email) {
        if (!enabled) throw new GenerationDisabledException();
        if (!users.tryConsumeGeneration(requireEmail(email), currentMonth(), MONTHLY_LIMIT)) {
            throw new GeminiRequestLimitExceededException();
        }
    }

    public int remaining(String email) {
        return Math.max(0, MONTHLY_LIMIT - users.generationsUsed(requireEmail(email), currentMonth()));
    }

    private static LocalDate currentMonth() {
        return LocalDate.now(ZoneOffset.UTC).withDayOfMonth(1);
    }

    private static String requireEmail(String email) {
        if (email == null || email.isBlank()) throw new IllegalArgumentException("Authenticated user is required.");
        return email;
    }
}
