package com.andy.recallify.study.service;

import com.andy.recallify.study.dto.ScoreDto;
import com.andy.recallify.study.model.McqScore;
import com.andy.recallify.study.repository.ScoreRepository;
import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.identity.api.IdentityUserLookup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScoreServiceTest {
    @Mock private ScoreRepository scoreRepository;
    @Mock private IdentityUserLookup identityUserLookup;
    @Mock private ContentSetLookupApi contentSetLookup;
    @InjectMocks private ScoreService scoreService;

    @Test
    void storePersistsScoreForSetAndUser() {
        when(identityUserLookup.requireIdByEmail("user@example.com")).thenReturn(42L);

        scoreService.store(new ScoreDto(4L, 8), "user@example.com");

        ArgumentCaptor<McqScore> captor = ArgumentCaptor.forClass(McqScore.class);
        verify(scoreRepository).save(captor.capture());
        assertThat(captor.getValue().getSetId()).isEqualTo(4L);
        assertThat(captor.getValue().getUserId()).isEqualTo(42L);
        assertThat(captor.getValue().getScore()).isEqualTo(8);
        assertThat(captor.getValue().getTakenAt()).isNotNull();
        verify(contentSetLookup).requireOwner(4L, "user@example.com");
    }

    @Test
    void storeRejectsMissingUser() {
        when(identityUserLookup.requireIdByEmail("missing@example.com"))
                .thenThrow(new IllegalArgumentException("User not found"));
        assertThatThrownBy(() -> scoreService.store(new ScoreDto(5L, 8), "missing@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
        verify(scoreRepository, never()).save(any());
    }

    @Test
    void storeRejectsNonOwner() {
        doThrow(new SecurityException("Forbidden")).when(contentSetLookup).requireOwner(4L, "user@example.com");
        assertThatThrownBy(() -> scoreService.store(new ScoreDto(4L, 8), "user@example.com"))
                .isInstanceOf(SecurityException.class).hasMessage("Forbidden");
        verifyNoInteractions(identityUserLookup, scoreRepository);
    }

    @Test
    void getScoresByIdReturnsRepositoryResults() {
        List<McqScore> scores = List.of(new McqScore(), new McqScore());
        when(scoreRepository.findAllBySetId(4L)).thenReturn(scores);

        assertThat(scoreService.getScoresById(4L, "user@example.com")).isSameAs(scores);
        verify(contentSetLookup).requireOwnerOrPublic(4L, "user@example.com");
    }
}
