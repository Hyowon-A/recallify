package com.andy.recallify.content.service;

import com.andy.recallify.shared.error.NotFoundException;

import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.SetRepository;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.UUID;

@Service
public class ContentSetLookupService implements ContentSetLookupApi {
    private final SetRepository setRepository;

    public ContentSetLookupService(SetRepository setRepository) {
        this.setRepository = setRepository;
    }

    @Override
    public Long resolveId(String publicId) {
        return parsePublicId(publicId)
                .flatMap(setRepository::findByPublicId)
                .map(Set::getId)
                .orElseThrow(() -> new NotFoundException("Set not found"));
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
    public void requireOwner(Long setId, Long userId) {
        if (!isOwner(findSet(setId), userId)) throw new SecurityException("Forbidden");
    }

    @Override
    public void requireOwnerOrPublic(Long setId, Long userId) {
        Set set = findSet(setId);
        if (!set.isPublic() && !isOwner(set, userId)) throw new NotFoundException("Set not found");
    }

    private Set findSet(Long setId) {
        return setRepository.findById(setId).orElseThrow(() -> new NotFoundException("Set not found"));
    }

    private boolean isOwner(Set set, Long userId) {
        return userId != null && set.getUserId().equals(userId);
    }
}
