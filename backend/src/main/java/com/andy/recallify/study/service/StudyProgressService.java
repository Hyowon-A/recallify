package com.andy.recallify.study.service;

import com.andy.recallify.shared.error.NotFoundException;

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
import java.time.Instant;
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
        Instant now = Instant.now();
        return switch (kind) {
            case MCQ -> mcqRepository.findAllByMcqIdIn(ids).stream()
                    .collect(Collectors.toMap(McqSRS::getMcqId, srs -> progress(srs, now)));
            case FLASHCARD -> flashcardRepository.findAllByFlashcardIdIn(ids).stream()
                    .collect(Collectors.toMap(FlashcardSRS::getFlashcardId, srs -> progress(srs, now)));
        };
    }

    @Override @Transactional
    public void review(StudyKind kind, Long id, int grade) {
        SrsScheduler.validateGrade(grade);
        Instant now = Instant.now();
        switch (kind) {
            case MCQ -> {
                McqSRS srs = mcqRepository.findByMcqId(id).orElseThrow(() -> new NotFoundException("MCQ not found"));
                applyReview(srs, grade, now);
                mcqRepository.save(srs);
            }
            case FLASHCARD -> {
                FlashcardSRS srs = flashcardRepository.findByFlashcardId(id).orElseThrow(() -> new NotFoundException("Flashcard not found"));
                applyReview(srs, grade, now);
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

    private StudyItemProgress progress(SrsItem srs, Instant now) {
        return new StudyItemProgress(srs.getInterval_hours(), srs.getEf(), srs.getRepetitions(), SrsScheduler.state(srs, now));
    }

    private void applyReview(SrsItem srs, int grade, Instant now) {
        SrsScheduler.Review result = SrsScheduler.review(grade, srs.getInterval_hours(), srs.getEf(), srs.getRepetitions());
        srs.setInterval_hours(result.intervalHours());
        srs.setEf(result.ease());
        srs.setRepetitions(result.repetitions());
        srs.setLastReviewedAt(Timestamp.from(now));
        srs.setNextReviewAt(Timestamp.from(now.plusSeconds(Math.round(result.intervalHours() * 3600d))));
    }
}
