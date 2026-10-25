package com.andy.recallify.content.service;

import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.SetRepository;
import com.andy.recallify.identity.api.IdentityUserLookup;
import org.springframework.stereotype.Service;

@Service
public class ContentSetLookupService implements ContentSetLookupApi {
    private final SetRepository setRepository;
    private final IdentityUserLookup identityUserLookup;

    public ContentSetLookupService(SetRepository setRepository, IdentityUserLookup identityUserLookup) {
        this.setRepository = setRepository;
        this.identityUserLookup = identityUserLookup;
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
