package com.andy.recallify.content.service;

import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.study.api.ScoreApi;
import com.andy.recallify.study.api.ScoreEntry;
import org.springframework.stereotype.Service;

import java.util.List;

/** Score routes live in content so access checks stay here and study never depends on content. */
@Service
public class SetScoreService {
    private final ContentSetLookupApi setLookup;
    private final ScoreApi scoreApi;

    public SetScoreService(ContentSetLookupApi setLookup, ScoreApi scoreApi) {
        this.setLookup = setLookup;
        this.scoreApi = scoreApi;
    }

    public void store(String setPublicId, int score, String email) {
        Long setId = setLookup.resolveId(setPublicId);
        setLookup.requireOwner(setId, email);
        scoreApi.record(setId, email, score);
    }

    public List<ScoreEntry> scores(String setPublicId, String email) {
        Long setId = setLookup.resolveId(setPublicId);
        setLookup.requireOwnerOrPublic(setId, email);
        return scoreApi.scores(setId);
    }
}
