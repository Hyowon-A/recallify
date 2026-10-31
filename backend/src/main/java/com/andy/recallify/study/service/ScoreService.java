package com.andy.recallify.study.service;

import com.andy.recallify.study.api.ScoreApi;
import com.andy.recallify.study.api.ScoreEntry;
import com.andy.recallify.study.model.McqScore;
import com.andy.recallify.study.repository.ScoreRepository;
import com.andy.recallify.identity.api.IdentityUserLookup;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class ScoreService implements ScoreApi {
    private final ScoreRepository scoreRepository;
    private final IdentityUserLookup identityUserLookup;

    public ScoreService(ScoreRepository scoreRepository, IdentityUserLookup identityUserLookup) {
        this.scoreRepository = scoreRepository;
        this.identityUserLookup = identityUserLookup;
    }

    @Override
    public void record(Long setId, String email, int score) {
        Long userId = identityUserLookup.requireIdByEmail(email);

        McqScore entry = new McqScore();
        entry.setSetId(setId);
        entry.setUserId(userId);
        entry.setScore(score);
        entry.setTakenAt(Timestamp.valueOf(LocalDateTime.now()));

        scoreRepository.save(entry);
    }

    @Override
    public List<ScoreEntry> scores(Long setId) {
        return scoreRepository.findAllBySetId(setId).stream()
                .map(s -> new ScoreEntry(s.getScore(), s.getTakenAt()))
                .toList();
    }
}
