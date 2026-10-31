package com.andy.recallify.study.api;

import java.sql.Timestamp;

public record ScoreEntry(int score, Timestamp takenAt) {
}
