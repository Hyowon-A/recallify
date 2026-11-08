package com.andy.recallify.content.controller;

import com.andy.recallify.content.dto.FlashcardDto;
import com.andy.recallify.content.dto.McqDto;
import com.andy.recallify.content.dto.ReviewRequest;
import com.andy.recallify.content.service.FlashcardService;
import com.andy.recallify.generation.api.GeminiRequestLimitExceededException;
import com.andy.recallify.generation.api.GenerationDisabledException;
import com.andy.recallify.content.api.ContentSetLookupApi;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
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

    @Autowired
    public FlashcardController(FlashcardService flashcardService, ContentSetLookupApi setLookup) {
        this.flashcardService = flashcardService;
        this.setLookup = setLookup;
    }

    @PostMapping(
            value = "/generate-from-pdf",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<?> generateFlashcardsFromPdf(
            @RequestParam("setId") String id,
            @RequestParam("count") Long count,
            @RequestParam("level") String level,
            @RequestPart("file") MultipartFile file,
            @AuthenticationPrincipal String email
    ) {
        try {
            flashcardService.generateAndSaveFlashcardsFromPdf(setLookup.resolveId(id), file, count, level, email);
            return ResponseEntity.ok(Map.of("setId", id));
        } catch (GeminiRequestLimitExceededException e) {
            return ResponseEntity.status(429).body("Monthly generation limit reached");
        } catch (GenerationDisabledException e) {
            return ResponseEntity.status(503).body("Generation is temporarily unavailable");
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Failed to generate flashcards");
        }
    }

    @GetMapping("/get/{setId}")
    public ResponseEntity<?> getFlashcards(@PathVariable String setId, @AuthenticationPrincipal String email) {
        try {
            List<FlashcardDto> flashcards = flashcardService.getFlashcards(setLookup.resolveId(setId), email);
            return ResponseEntity.ok(flashcards);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Failed to get flashcards: " + e.getMessage());
        }
    }

    @PostMapping("/SRS/update/{id}")
    public ResponseEntity<?> updateFlashcardSRS(@RequestBody ReviewRequest updateSRSRequest, @PathVariable Long id, @AuthenticationPrincipal String email) {
        try {
            flashcardService.updateFlashcardSRS(id, updateSRSRequest.grade(), email);
            return ResponseEntity.ok().build();
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            return  ResponseEntity.internalServerError().body("Failed to update flashcards: " + e.getMessage());
        }
    }

}
