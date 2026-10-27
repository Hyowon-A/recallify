package com.andy.recallify.study.service;

import com.andy.recallify.study.model.McqSRS;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SrsSchedulerTest {
    @Test
    void appliesAgainHardGoodAndEasyAdjustments() {
        var again = SrsScheduler.review(1, 30, 2.5f, 3);
        var hard = SrsScheduler.review(2, 30, 2.5f, 3);
        var good = SrsScheduler.review(3, 30, 2.5f, 3);
        var easy = SrsScheduler.review(4, 30, 2.5f, 3);

        assertThat(again).isEqualTo(new SrsScheduler.Review(24, 2.3f, 0));
        assertThat(hard).isEqualTo(new SrsScheduler.Review(60, 2.35f, 4));
        assertThat(good).isEqualTo(new SrsScheduler.Review(75, 2.5f, 4));
        assertThat(easy).isEqualTo(new SrsScheduler.Review(97.5f, 2.65f, 4));
    }

    @Test
    void rejectsGradesOutsideOneThroughFour() {
        for (int grade : new int[]{0, 5}) {
            assertThatThrownBy(() -> SrsScheduler.review(grade, 1, 2.5f, 0))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Grade must be between 1 and 4.");
        }
    }

    @Test
    void dueStateUsesNextReviewInstantAtTheBoundaryForEveryRepetitionCount() {
        Instant now = Instant.parse("2026-10-27T12:00:00Z");
        McqSRS due = progress(1, now);
        McqSRS upcomingLearn = progress(2, now.plusNanos(1));
        McqSRS upcomingReview = progress(3, now.plusNanos(1));

        assertThat(SrsScheduler.state(due, now)).isEqualTo("due");
        assertThat(SrsScheduler.state(upcomingLearn, now)).isEqualTo("learn");
        assertThat(SrsScheduler.state(upcomingReview, now)).isEmpty();
    }

    private static McqSRS progress(int repetitions, Instant nextReviewAt) {
        McqSRS srs = new McqSRS(1L, 12, repetitions, 2.5f, null, null);
        srs.setLastReviewedAt(Timestamp.from(nextReviewAt.minusSeconds(3600)));
        srs.setNextReviewAt(Timestamp.from(nextReviewAt));
        return srs;
    }
}
