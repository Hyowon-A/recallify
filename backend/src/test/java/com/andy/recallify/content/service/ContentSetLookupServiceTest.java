package com.andy.recallify.content.service;

import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.SetRepository;
import com.andy.recallify.identity.api.IdentityUserLookup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContentSetLookupServiceTest {
    @Mock private SetRepository setRepository;
    @Mock private IdentityUserLookup identityUserLookup;
    @InjectMocks private ContentSetLookupService service;

    @Test
    void ownerCanReadPrivateSetAndWriteToIt() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(7L, false)));
        when(identityUserLookup.requireIdByEmail("owner@example.com")).thenReturn(7L);

        service.requireOwnerOrPublic(1L, "owner@example.com");
        service.requireOwner(1L, "owner@example.com");
    }

    @Test
    void nonOwnerCanReadPublicSetButCannotWrite() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(7L, true)));
        when(identityUserLookup.requireIdByEmail("viewer@example.com")).thenReturn(8L);

        service.requireOwnerOrPublic(1L, "viewer@example.com");
        assertThatThrownBy(() -> service.requireOwner(1L, "viewer@example.com"))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void nonOwnerCannotReadOrWritePrivateSet() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(7L, false)));
        when(identityUserLookup.requireIdByEmail("viewer@example.com")).thenReturn(8L);

        assertThatThrownBy(() -> service.requireOwnerOrPublic(1L, "viewer@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
        assertThatThrownBy(() -> service.requireOwner(1L, "viewer@example.com"))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void missingSetIsRejectedForReadsAndWrites() {
        when(setRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.requireOwnerOrPublic(1L, "viewer@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
        assertThatThrownBy(() -> service.requireOwner(1L, "viewer@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
    }

    private Set set(Long ownerId, boolean isPublic) {
        Set set = new Set();
        set.setUserId(ownerId);
        set.setPublic(isPublic);
        return set;
    }
}
