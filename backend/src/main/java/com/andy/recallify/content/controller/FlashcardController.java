package com.andy.recallify.content.controller;

import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.content.dto.FlashcardDto;
import com.andy.recallify.content.dto.ReviewRequest;
import com.andy.recallify.content.service.FlashcardService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(path="api/flashcard")
public class FlashcardController {
    private final FlashcardService flashcardService;
    private final ContentSetLookupApi setLookup;

    public FlashcardController(FlashcardService flashcardService, ContentSetLookupApi setLookup) {
        this.flashcardService = flashcardService;
        this.setLookup = setLookup;
    }

    @PostMapping(value = "/generate-from-pdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> generateFlashcardsFromPdf(
            @RequestParam("setId") String id,
            @RequestParam("count") Long count,
            @RequestParam("level") String level,
            @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal Long userId
    ) throws Exception {
        flashcardService.generateAndSaveFlashcardsFromPdf(setLookup.resolveId(id), file, count, level, userId);
        return ResponseEntity.ok(Map.of("setId", id));
    }

    @GetMapping("/get/{setId}")
    public List<FlashcardDto> getFlashcards(@PathVariable String setId, @AuthenticationPrincipal Long userId) {
        return flashcardService.getFlashcards(setLookup.resolveId(setId), userId);
    }

    @PostMapping("/SRS/update/{id}")
    public ResponseEntity<?> updateFlashcardSRS(@RequestBody ReviewRequest request, @PathVariable Long id, @AuthenticationPrincipal Long userId) {
        flashcardService.updateFlashcardSRS(id, request.grade(), userId);
        return ResponseEntity.ok().build();
    }
}
