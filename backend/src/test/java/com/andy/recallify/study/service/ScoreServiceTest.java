package com.andy.recallify.study.service;

import com.andy.recallify.study.api.ScoreEntry;
import com.andy.recallify.study.model.McqScore;
import com.andy.recallify.study.repository.ScoreRepository;
import com.andy.recallify.identity.api.IdentityUserLookup;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.Timestamp;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScoreServiceTest {
    @Mock private ScoreRepository scoreRepository;
    @Mock private IdentityUserLookup identityUserLookup;
    @InjectMocks private ScoreService scoreService;

    @Test
    void recordPersistsScoreForSetAndUser() {
        when(identityUserLookup.requireIdByEmail("user@example.com")).thenReturn(42L);

        scoreService.record(4L, "user@example.com", 8);

        ArgumentCaptor<McqScore> captor = ArgumentCaptor.forClass(McqScore.class);
        verify(scoreRepository).save(captor.capture());
        assertThat(captor.getValue().getSetId()).isEqualTo(4L);
        assertThat(captor.getValue().getUserId()).isEqualTo(42L);
        assertThat(captor.getValue().getScore()).isEqualTo(8);
        assertThat(captor.getValue().getTakenAt()).isNotNull();
    }

    @Test
    void recordRejectsMissingUser() {
        when(identityUserLookup.requireIdByEmail("missing@example.com"))
                .thenThrow(new IllegalArgumentException("User not found"));

        assertThatThrownBy(() -> scoreService.record(5L, "missing@example.com", 8))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
        verify(scoreRepository, never()).save(any());
    }

    @Test
    void scoresMapsRepositoryResults() {
        McqScore stored = new McqScore();
        stored.setScore(7);
        Timestamp takenAt = Timestamp.valueOf("2026-10-31 10:00:00");
        stored.setTakenAt(takenAt);
        when(scoreRepository.findAllBySetId(4L)).thenReturn(List.of(stored));

        assertThat(scoreService.scores(4L)).containsExactly(new ScoreEntry(7, takenAt));
    }
}
