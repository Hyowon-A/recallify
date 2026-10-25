package com.andy.recallify.study.service;

import com.andy.recallify.study.model.McqScore;
import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.study.dto.ScoreDto;
import com.andy.recallify.study.repository.ScoreRepository;
import com.andy.recallify.identity.api.IdentityUserLookup;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;

@Service
public class ScoreService {
    private final ScoreRepository scoreRepository;
    private final IdentityUserLookup identityUserLookup;
    private final ContentSetLookupApi contentSetLookup;

    public ScoreService(ScoreRepository scoreRepository, IdentityUserLookup identityUserLookup, ContentSetLookupApi contentSetLookup) {
        this.scoreRepository = scoreRepository;
        this.identityUserLookup = identityUserLookup;
        this.contentSetLookup = contentSetLookup;
    }

    public void store(ScoreDto dto, String email) {
        contentSetLookup.requireOwner(dto.setId(), email);
        Long userId = identityUserLookup.requireIdByEmail(email);

        McqScore score = new McqScore();
        score.setSetId(dto.setId());
        score.setUserId(userId);
        score.setScore(dto.score());
        score.setTakenAt(Timestamp.valueOf(LocalDateTime.now()));

        scoreRepository.save(score);
    }

    public List<McqScore> getScoresById(Long setId, String email) {
        contentSetLookup.requireOwnerOrPublic(setId, email);
        return scoreRepository.findAllBySetId(setId);
    }
}
