package com.andy.recallify.content.api;

public interface ContentSetLookupApi {
    /** Internal id for a set's public UUID; throws IllegalArgumentException("Set not found"). */
    Long resolveId(String publicId);
    void requireOwner(Long setId, Long userId);
    void requireOwnerOrPublic(Long setId, Long userId);
}
