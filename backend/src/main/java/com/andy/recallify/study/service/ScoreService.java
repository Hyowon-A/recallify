package com.andy.recallify.study.service;

import com.andy.recallify.study.api.ScoreApi;
import com.andy.recallify.study.api.ScoreEntry;
import com.andy.recallify.study.model.McqScore;
import com.andy.recallify.study.repository.ScoreRepository;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class ScoreService implements ScoreApi {
    private final ScoreRepository scoreRepository;

    public ScoreService(ScoreRepository scoreRepository) {
        this.scoreRepository = scoreRepository;
    }

    @Override
    public void record(Long setId, Long userId, int score) {
        McqScore entry = new McqScore();
        entry.setSetId(setId);
        entry.setUserId(userId);
        entry.setScore(score);
        entry.setTakenAt(Timestamp.valueOf(LocalDateTime.now()));

        scoreRepository.save(entry);
    }

    @Override
    public List<ScoreEntry> scores(Long setId, Long userId) {
        return scoreRepository.findAllBySetIdAndUserId(setId, userId).stream()
                .map(s -> new ScoreEntry(s.getScore(), s.getTakenAt()))
                .toList();
    }
}
