package com.andy.recallify.generation.controller;

import com.andy.recallify.generation.service.GeminiService;
import com.andy.recallify.generation.api.GeminiRequestLimitExceededException;
import com.andy.recallify.generation.api.GenerationDisabledException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import java.util.Map;

@RestController
@RequestMapping("/ai/")
public class GeminiController {

    private final GeminiService geminiService;

    public GeminiController(GeminiService geminiService) {
        this.geminiService = geminiService;
    }

    @PostMapping("/generateMcqs")
    public ResponseEntity<?> generateMcqs(@RequestBody Map<String, String> request, @AuthenticationPrincipal String email) {
        String inputText = request.get("text");
        Long count = Long.parseLong(request.get("count"));
        String level = request.get("level");
        if (inputText == null || inputText.isBlank()) {
            return ResponseEntity.badRequest().body("Input text is required");
        }

        try {
            String jsonMcqs = geminiService.generateMcqs(inputText, count, level, email);
            return ResponseEntity.ok(Map.of("mcqs", jsonMcqs));
        } catch (GeminiRequestLimitExceededException e) {
            return ResponseEntity.status(429).body(Map.of("error", "Monthly generation limit reached"));
        } catch (GenerationDisabledException e) {
            return ResponseEntity.status(503).body(Map.of("error", "Generation is temporarily unavailable"));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Failed to generate MCQs");
        }
    }

    @PostMapping("/generateFlashcards")
    public ResponseEntity<?> generateFlashcards(@RequestBody Map<String, String> request, @AuthenticationPrincipal String email) {
        String inputText = request.get("text");
        Long count = Long.parseLong(request.get("count"));
        String level = request.get("level");
        if (inputText == null || inputText.isBlank()) {
            return ResponseEntity.badRequest().body("Input text is required");
        }

        try {
            String jsonFlashcards = geminiService.generateFlashcards(inputText, count, level, email);
            return ResponseEntity.ok(Map.of("mcqs", jsonFlashcards));
        } catch (GeminiRequestLimitExceededException e) {
            return ResponseEntity.status(429).body(Map.of("error", "Monthly generation limit reached"));
        } catch (GenerationDisabledException e) {
            return ResponseEntity.status(503).body(Map.of("error", "Generation is temporarily unavailable"));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Failed to generate flashcards");
        }
    }
}
