package com.andy.recallify.content.api;

public interface ContentSetLookupApi {
    void requireOwner(Long setId, String email);
    void requireOwnerOrPublic(Long setId, String email);
}
