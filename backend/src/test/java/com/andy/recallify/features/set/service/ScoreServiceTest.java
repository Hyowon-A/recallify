package com.andy.recallify.features.set.service;

import com.andy.recallify.features.set.dto.ScoreDto;
import com.andy.recallify.features.set.model.McqScore;
import com.andy.recallify.features.set.model.Set;
import com.andy.recallify.features.set.repository.ScoreRepository;
import com.andy.recallify.features.set.repository.SetRepository;
import com.andy.recallify.features.user.model.User;
import com.andy.recallify.features.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ScoreServiceTest {
    @Mock private SetRepository setRepository;
    @Mock private ScoreRepository scoreRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private ScoreService scoreService;

    @Test
    void storePersistsScoreForSetAndUser() {
        Set set = new Set();
        User user = new User();
        when(setRepository.findById(4L)).thenReturn(Optional.of(set));
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));

        scoreService.store(new ScoreDto(4L, 8), "user@example.com");

        ArgumentCaptor<McqScore> captor = ArgumentCaptor.forClass(McqScore.class);
        verify(scoreRepository).save(captor.capture());
        assertThat(captor.getValue().getSet()).isSameAs(set);
        assertThat(captor.getValue().getUser()).isSameAs(user);
        assertThat(captor.getValue().getScore()).isEqualTo(8);
        assertThat(captor.getValue().getTakenAt()).isNotNull();
    }

    @Test
    void storeRejectsMissingSetOrUser() {
        when(setRepository.findById(4L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> scoreService.store(new ScoreDto(4L, 8), "user@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");

        Set set = new Set();
        when(setRepository.findById(5L)).thenReturn(Optional.of(set));
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> scoreService.store(new ScoreDto(5L, 8), "missing@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
        verify(scoreRepository, never()).save(any());
    }

    @Test
    void getScoresByIdReturnsRepositoryResults() {
        List<McqScore> scores = List.of(new McqScore(), new McqScore());
        when(scoreRepository.findBySetId(4L)).thenReturn(scores);

        assertThat(scoreService.getScoresById(4L)).isSameAs(scores);
    }
}
