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
    @InjectMocks private ContentSetLookupService service;

    @Test
    void ownerCanReadPrivateSetAndWriteToIt() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(7L, false)));

        service.requireOwnerOrPublic(1L, 7L);
        service.requireOwner(1L, 7L);
    }

    @Test
    void nonOwnerCanReadPublicSetButCannotWrite() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(7L, true)));

        service.requireOwnerOrPublic(1L, 8L);
        assertThatThrownBy(() -> service.requireOwner(1L, 8L))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void nonOwnerCannotReadOrWritePrivateSet() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(7L, false)));

        assertThatThrownBy(() -> service.requireOwnerOrPublic(1L, 8L))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
        assertThatThrownBy(() -> service.requireOwner(1L, 8L))
                .isInstanceOf(SecurityException.class);
    }

    @Test
    void missingSetIsRejectedForReadsAndWrites() {
        when(setRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.requireOwnerOrPublic(1L, 8L))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
        assertThatThrownBy(() -> service.requireOwner(1L, 8L))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
    }

    private Set set(Long ownerId, boolean isPublic) {
        Set set = new Set();
        set.setUserId(ownerId);
        set.setPublic(isPublic);
        return set;
    }
}
