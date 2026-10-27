package com.andy.recallify.study.service;

import com.andy.recallify.study.model.SrsItem;

import java.time.Instant;

final class SrsScheduler {
    private SrsScheduler() {}

    static Review review(int grade, float intervalHours, float ease, int repetitions) {
        validateGrade(grade);

        if (grade == 1) {
            return new Review(repetitions == 0 ? 1 : 24, Math.max(1.3f, ease - 0.2f), 0);
        }

        int nextRepetitions = repetitions + 1;
        double nextInterval = switch (nextRepetitions) {
            case 1 -> grade == 2 ? 12 : grade == 3 ? 24 : 48;
            case 2 -> grade == 2 ? 72 : grade == 3 ? 144 : 288;
            default -> intervalHours * ease * (grade == 2 ? 0.8 : grade == 4 ? 1.3 : 1);
        };
        float nextEase = Math.max(1.3f, ease + switch (grade) {
            case 2 -> -0.15f;
            case 3 -> 0;
            case 4 -> 0.15f;
            default -> throw new IllegalArgumentException("Grade must be between 1 and 4.");
        });
        return new Review((float) Math.min(nextInterval, 1440), nextEase, nextRepetitions);
    }

    static void validateGrade(int grade) {
        if (grade < 1 || grade > 4) throw new IllegalArgumentException("Grade must be between 1 and 4.");
    }

    static String state(SrsItem srs, Instant now) {
        if (srs.getLastReviewedAt() == null) return "newC";
        if (srs.getNextReviewAt() != null && !srs.getNextReviewAt().toInstant().isAfter(now)) return "due";
        return srs.getRepetitions() <= 2 ? "learn" : "";
    }

    record Review(float intervalHours, float ease, int repetitions) {}
}
