package com.andy.recallify.generation.controller;

import com.andy.recallify.generation.service.GeminiRequestLimiter;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/generation")
public class GenerationQuotaController {
    private final GeminiRequestLimiter requestLimiter;

    public GenerationQuotaController(GeminiRequestLimiter requestLimiter) {
        this.requestLimiter = requestLimiter;
    }

    @GetMapping("/requestsRemaining")
    public ResponseEntity<?> requestsRemaining(@AuthenticationPrincipal String email) {
        return ResponseEntity.ok(Map.of("remaining", requestLimiter.remaining(email), "limit", GeminiRequestLimiter.MONTHLY_LIMIT));
    }
}
