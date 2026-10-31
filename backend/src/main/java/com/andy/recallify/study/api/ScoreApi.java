package com.andy.recallify.study.api;

import java.util.List;

/** Quiz scores per set. Callers (content) check set access before calling. */
public interface ScoreApi {
    void record(Long setId, String email, int score);
    List<ScoreEntry> scores(Long setId);
}
