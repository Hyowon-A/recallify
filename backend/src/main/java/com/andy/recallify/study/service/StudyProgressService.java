package com.andy.recallify.study.service;

import com.andy.recallify.study.api.StudyItemProgress;
import com.andy.recallify.study.api.StudyKind;
import com.andy.recallify.study.api.StudyProgressApi;
import com.andy.recallify.study.model.FlashcardSRS;
import com.andy.recallify.study.model.McqSRS;
import com.andy.recallify.study.model.SrsItem;
import com.andy.recallify.study.repository.FlashcardSRSRepository;
import com.andy.recallify.study.repository.McqSRSRepository;
import com.andy.recallify.study.repository.ScoreRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class StudyProgressService implements StudyProgressApi {
    private final McqSRSRepository mcqRepository;
    private final FlashcardSRSRepository flashcardRepository;
    private final ScoreRepository scoreRepository;

    public StudyProgressService(McqSRSRepository mcqRepository, FlashcardSRSRepository flashcardRepository, ScoreRepository scoreRepository) {
        this.mcqRepository = mcqRepository;
        this.flashcardRepository = flashcardRepository;
        this.scoreRepository = scoreRepository;
    }

    @Override @Transactional
    public void initialize(StudyKind kind, List<Long> ids) {
        switch (kind) {
            case MCQ -> mcqRepository.saveAll(ids.stream().map(id -> new McqSRS(id, 0, 0, 2.5f, null, null)).toList());
            case FLASHCARD -> flashcardRepository.saveAll(ids.stream().map(id -> new FlashcardSRS(id, 0, 0, 2.5f, null, null)).toList());
        }
    }

    @Override @Transactional(readOnly = true)
    public Map<Long, StudyItemProgress> progress(StudyKind kind, List<Long> ids) {
        return switch (kind) {
            case MCQ -> mcqRepository.findAllByMcqIdIn(ids).stream()
                    .collect(Collectors.toMap(McqSRS::getMcqId, this::progress));
            case FLASHCARD -> flashcardRepository.findAllByFlashcardIdIn(ids).stream()
                    .collect(Collectors.toMap(FlashcardSRS::getFlashcardId, this::progress));
        };
    }

    @Override @Transactional
    public void review(StudyKind kind, Long id, int grade) {
        switch (kind) {
            case MCQ -> {
                McqSRS srs = mcqRepository.findByMcqId(id).orElseThrow(() -> new IllegalArgumentException("MCQ not found"));
                applyReview(srs, grade);
                mcqRepository.save(srs);
            }
            case FLASHCARD -> {
                FlashcardSRS srs = flashcardRepository.findByFlashcardId(id).orElseThrow(() -> new IllegalArgumentException("Flashcard not found"));
                applyReview(srs, grade);
                flashcardRepository.save(srs);
            }
        }
    }

    @Override @Transactional
    public void delete(StudyKind kind, List<Long> ids) {
        if (ids.isEmpty()) return;
        switch (kind) {
            case MCQ -> mcqRepository.deleteAllByMcqIdIn(ids);
            case FLASHCARD -> flashcardRepository.deleteAllByFlashcardIdIn(ids);
        }
    }

    @Override @Transactional
    public void deleteSet(Long setId, List<Long> mcqIds, List<Long> flashcardIds) {
        delete(StudyKind.MCQ, mcqIds);
        delete(StudyKind.FLASHCARD, flashcardIds);
        scoreRepository.deleteAllBySetId(setId);
    }

    private StudyItemProgress progress(SrsItem srs) {
        String state = srs.getLastReviewedAt() == null ? "newC"
                : srs.getRepetitions() <= 2 ? "learn"
                : srs.getNextReviewAt() != null && srs.getNextReviewAt().before(Timestamp.valueOf(LocalDateTime.now())) ? "due" : "";
        return new StudyItemProgress(srs.getInterval_hours(), srs.getEf(), srs.getRepetitions(), state);
    }

    private void applyReview(SrsItem srs, int grade) {
        Review result = estimate(grade, srs.getInterval_hours(), srs.getEf(), srs.getRepetitions());
        srs.setInterval_hours(result.intervalHours());
        srs.setEf(result.ef());
        srs.setRepetitions(result.repetitions());
        srs.setLastReviewedAt(Timestamp.valueOf(LocalDateTime.now()));
        srs.setNextReviewAt(Timestamp.valueOf(LocalDateTime.now().plusMinutes(Math.round(result.intervalHours() * 60))));
    }

    private Review estimate(int grade, float intervalHours, float ef, int repetitions) {
        int nextRepetitions = repetitions;
        double nextEf = ef;
        double nextInterval;
        if (grade < 2) {
            nextInterval = repetitions == 0 ? 1 : 24;
            nextRepetitions = 0;
            nextEf = Math.max(1.3, ef - 0.2);
        } else {
            nextRepetitions++;
            if (nextRepetitions == 1) nextInterval = grade == 2 ? 12 : grade == 3 ? 24 : 48;
            else if (nextRepetitions == 2) nextInterval = grade == 2 ? 72 : grade == 3 ? 144 : 288;
            else {
                nextInterval = intervalHours * nextEf;
                if (grade == 2) nextInterval *= 0.8;
                else if (grade == 4) nextInterval *= 1.3;
            }
            nextEf = Math.max(1.3, ef + (0.1 - (5 - grade) * (0.08 + (5 - grade) * 0.02)));
        }
        return new Review((float) Math.min(nextInterval, 1440), (float) nextEf, nextRepetitions);
    }

    private record Review(float intervalHours, float ef, int repetitions) {}
}
