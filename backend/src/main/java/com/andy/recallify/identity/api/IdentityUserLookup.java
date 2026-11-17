package com.andy.recallify.identity.api;

import java.time.LocalDate;

public interface IdentityUserLookup {
    boolean isSessionVersionCurrent(Long userId, long sessionVersion);

    /** Atomically counts one generation against {@code month}; false if the user is at {@code limit}. */
    boolean tryConsumeGeneration(Long userId, LocalDate month, int limit);

    int generationsUsed(Long userId, LocalDate month);
}
