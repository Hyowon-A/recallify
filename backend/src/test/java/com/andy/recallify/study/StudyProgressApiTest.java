package com.andy.recallify.study;

import com.andy.recallify.study.model.McqSRS;
import com.andy.recallify.study.repository.FlashcardSRSRepository;
import com.andy.recallify.study.repository.McqSRSRepository;
import com.andy.recallify.study.repository.ScoreRepository;
import com.andy.recallify.study.service.StudyProgressService;
import com.andy.recallify.study.api.StudyKind;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StudyProgressApiTest {
    @Mock private McqSRSRepository mcqRepository;
    @Mock private FlashcardSRSRepository flashcardRepository;
    @Mock private ScoreRepository scoreRepository;

    private StudyProgressService api() {
        return new StudyProgressService(mcqRepository, flashcardRepository, scoreRepository);
    }

    @Test
    void reviewsItemsByIdAndCapsTheIntervalAtSixtyDays() {
        McqSRS progress = new McqSRS(17L, 2000, 3, 2.5f, null, null);
        when(mcqRepository.findByMcqId(17L)).thenReturn(java.util.Optional.of(progress));

        api().review(StudyKind.MCQ, 17L, 2);

        assertThat(progress.getInterval_hours()).isEqualTo(1440);
        assertThat(progress.getRepetitions()).isEqualTo(4);
        assertThat(progress.getLastReviewedAt()).isNotNull();
        assertThat(progress.getNextReviewAt()).isNotNull();
        verify(mcqRepository).save(progress);
    }

    @Test
    void missingProgressIsReported() {
        when(mcqRepository.findByMcqId(17L)).thenReturn(java.util.Optional.empty());
        assertThatThrownBy(() -> api().review(StudyKind.MCQ, 17L, 3))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("MCQ not found");
    }

    @Test
    void reviewGradesKeepTheirExistingIntervals() {
        int id = 20;
        for (ReviewCase review : List.of(
                new ReviewCase(1, 0, 30, 1),
                new ReviewCase(2, 0, 30, 12),
                new ReviewCase(3, 0, 30, 24),
                new ReviewCase(4, 0, 30, 48),
                new ReviewCase(2, 1, 30, 72),
                new ReviewCase(3, 1, 30, 144),
                new ReviewCase(4, 1, 30, 288))) {
            McqSRS progress = new McqSRS((long) id, review.intervalHours(), review.repetitions(), 2.5f, null, null);
            when(mcqRepository.findByMcqId((long) id)).thenReturn(java.util.Optional.of(progress));

            api().review(StudyKind.MCQ, (long) id, review.grade());

            assertThat(progress.getInterval_hours()).isEqualTo(review.expectedInterval());
            id++;
        }
    }

    private record ReviewCase(int grade, int repetitions, float intervalHours, float expectedInterval) {}
}
