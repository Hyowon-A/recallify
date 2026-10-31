package com.andy.recallify.content.service;

import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.SetRepository;
import com.andy.recallify.identity.api.IdentityUserLookup;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class ContentSetLookupService implements ContentSetLookupApi {
    private final SetRepository setRepository;
    private final IdentityUserLookup identityUserLookup;

    public ContentSetLookupService(SetRepository setRepository, IdentityUserLookup identityUserLookup) {
        this.setRepository = setRepository;
        this.identityUserLookup = identityUserLookup;
    }

    @Override
    public Long resolveId(String publicId) {
        return parsePublicId(publicId)
                .flatMap(setRepository::findByPublicId)
                .map(Set::getId)
                .orElseThrow(() -> new IllegalArgumentException("Set not found"));
    }

    /** Null or malformed input is "not found", never an exception of its own. */
    static Optional<UUID> parsePublicId(String value) {
        if (value == null) return Optional.empty();
        try {
            return Optional.of(UUID.fromString(value));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    /** Old numeric set ids, still accepted only where old bookmarked links land. */
    static Optional<Long> parseLegacyId(String value) {
        if (value == null) return Optional.empty();
        try {
            return Optional.of(Long.parseLong(value));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    @Override
    public void requireOwner(Long setId, String email) {
        if (!isOwner(findSet(setId), email)) throw new SecurityException("Forbidden");
    }

    @Override
    public void requireOwnerOrPublic(Long setId, String email) {
        Set set = findSet(setId);
        if (!set.isPublic() && !isOwner(set, email)) throw new IllegalArgumentException("Set not found");
    }

    private Set findSet(Long setId) {
        return setRepository.findById(setId).orElseThrow(() -> new IllegalArgumentException("Set not found"));
    }

    private boolean isOwner(Set set, String email) {
        if (email == null) return false;
        try {
            return set.getUserId().equals(identityUserLookup.requireIdByEmail(email));
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }
}
