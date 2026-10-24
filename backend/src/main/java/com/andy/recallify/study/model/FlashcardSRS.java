package com.andy.recallify.study.model;

import jakarta.persistence.*;

import java.sql.Timestamp;

@Entity
@Table(
        name = "flashcard_srs",
        indexes = {
                @Index(name = "idx_flashcard_id", columnList = "flashcard_id")
        })
public class FlashcardSRS extends SrsItem {
    @Column(name = "flashcard_id", nullable = false, unique = true)
    private Long flashcardId;

    public FlashcardSRS(Long flashcardId, float interval_hours, int repetitions, float ef, Timestamp lastReviewedAt, Timestamp nextReviewAt) {
        super(interval_hours, repetitions, ef, lastReviewedAt, nextReviewAt);
        this.flashcardId = flashcardId;
    }

    public FlashcardSRS() {}

    public Long getFlashcardId() { return flashcardId; }
    public void setFlashcardId(Long flashcardId) { this.flashcardId = flashcardId; }
}
