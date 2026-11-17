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
    @InjectMocks private ScoreService scoreService;

    @Test
    void recordPersistsScoreForSetAndUser() {

        scoreService.record(4L, 42L, 8);

        ArgumentCaptor<McqScore> captor = ArgumentCaptor.forClass(McqScore.class);
        verify(scoreRepository).save(captor.capture());
        assertThat(captor.getValue().getSetId()).isEqualTo(4L);
        assertThat(captor.getValue().getUserId()).isEqualTo(42L);
        assertThat(captor.getValue().getScore()).isEqualTo(8);
        assertThat(captor.getValue().getTakenAt()).isNotNull();
    }

    @Test
    void scoresMapsRepositoryResults() {
        McqScore stored = new McqScore();
        stored.setScore(7);
        Timestamp takenAt = Timestamp.valueOf("2026-10-31 10:00:00");
        stored.setTakenAt(takenAt);
        when(scoreRepository.findAllBySetIdAndUserId(4L, 9L)).thenReturn(List.of(stored));

        assertThat(scoreService.scores(4L, 9L)).containsExactly(new ScoreEntry(7, takenAt));
    }
}
