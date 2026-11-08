package com.andy.recallify.identity.api;

import java.time.LocalDate;

public interface IdentityUserLookup {
    Long requireIdByEmail(String email);

    boolean isSessionVersionCurrent(String email, long sessionVersion);

    /** Atomically counts one generation against {@code month}; false if the user is at {@code limit}. */
    boolean tryConsumeGeneration(String email, LocalDate month, int limit);

    int generationsUsed(String email, LocalDate month);
}
