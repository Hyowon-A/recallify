package com.andy.recallify.study.model;

import jakarta.persistence.*;

import java.sql.Timestamp;

@Entity
@Table(name = "mcq_srs")
public class McqSRS extends SrsItem {
    @Column(name = "mcq_id", nullable = false, unique = true)
    private Long mcqId;

    public McqSRS(Long mcqId, float interval_hours, int repetitions, float ef, Timestamp lastReviewedAt, Timestamp nextReviewAt) {
        super(interval_hours, repetitions, ef, lastReviewedAt, nextReviewAt);
        this.mcqId = mcqId;
    }

    public McqSRS() {}

    public Long getMcqId() { return mcqId; }
    public void setMcqId(Long mcqId) { this.mcqId = mcqId; }
}
