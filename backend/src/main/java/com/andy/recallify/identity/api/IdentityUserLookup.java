package com.andy.recallify.identity.api;

public interface IdentityUserLookup {
    Long requireIdByEmail(String email);
}
