package com.andy.recallify.content.service;

import com.andy.recallify.shared.error.NotFoundException;

import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.generation.api.GenerationApi;
import com.andy.recallify.content.dto.FlashcardDto;
import com.andy.recallify.study.api.StudyItemProgress;
import com.andy.recallify.study.api.StudyKind;
import com.andy.recallify.study.api.StudyProgressApi;
import com.andy.recallify.content.model.Flashcard;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.FlashcardRepository;
import com.andy.recallify.content.repository.SetRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.andy.recallify.generation.api.GenerationFailedException;
import com.fasterxml.jackson.core.JsonProcessingException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@Service
public class FlashcardService {

    private final FlashcardRepository flashcardRepository;
    private final SetRepository setRepository;
    private final GenerationApi generationApi;
    private final FlashcardParser flashcardParser;
    private final StudyProgressApi studyProgressApi;
    private final ContentSetLookupApi contentSetLookup;

    @Autowired
    public FlashcardService(FlashcardRepository flashcardRepository, SetRepository setRepository, GenerationApi generationApi, FlashcardParser flashcardParser, StudyProgressApi studyProgressApi, ContentSetLookupApi contentSetLookup) {
        this.flashcardRepository = flashcardRepository;
        this.setRepository = setRepository;
        this.generationApi = generationApi;
        this.flashcardParser = flashcardParser;
        this.studyProgressApi = studyProgressApi;
        this.contentSetLookup = contentSetLookup;
    }

    public void generateAndSaveFlashcardsFromPdf(Long setId, MultipartFile file, Long count, String level, Long userId) throws Exception {
        contentSetLookup.requireOwner(setId, userId);
        Set set = setRepository.findById(setId)
                .orElseThrow(() -> new NotFoundException("Set not found"));

        String extractedText = generationApi.extractTextFromPdf(file);

        String rawJson = generationApi.generateFlashcards(extractedText, count, level, userId);

        List<Flashcard> flashcards;
        try {
            flashcards = flashcardParser.parse(rawJson, set);  // attach set to each item
        } catch (JsonProcessingException e) {
            throw new GenerationFailedException(GenerationFailedException.Kind.INVALID_OUTPUT, "Generated content did not match the expected shape");
        }

        studyProgressApi.initialize(StudyKind.FLASHCARD, flashcardRepository.saveAll(flashcards).stream().map(Flashcard::getId).toList());
    }

    public List<FlashcardDto> getFlashcards(Long setId, Long userId) {
        contentSetLookup.requireOwnerOrPublic(setId, userId);
        List<Flashcard> flashcards = flashcardRepository.findBySetId(setId);
        Map<Long, StudyItemProgress> progress = studyProgressApi.progress(StudyKind.FLASHCARD, flashcards.stream().map(Flashcard::getId).toList());
        return flashcards.stream()
                .map(card -> toFlashcard(card, progress.get(card.getId())))
                .toList();
    }

    private FlashcardDto toFlashcard(Flashcard flashcard, StudyItemProgress flashcardSRS) {
        if (flashcardSRS == null) throw new NotFoundException("Flashcard not found");

        return new FlashcardDto(flashcard.getId(), flashcard.getFront(), flashcard.getBack(),
                                flashcardSRS.intervalHours(), flashcardSRS.ef(), flashcardSRS.repetitions(),
                                flashcardSRS.state());
    }

    @Transactional
    public void updateFlashcardSRS(Long flashcardId, int grade, Long userId) {
        Flashcard flashcard = flashcardRepository.findById(flashcardId)
                .orElseThrow(() -> new NotFoundException("Flashcard not found"));
        contentSetLookup.requireOwner(flashcard.getSet().getId(), userId);
        studyProgressApi.review(StudyKind.FLASHCARD, flashcardId, grade);
    }
}
