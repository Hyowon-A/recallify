package com.andy.recallify.content.controller;

import com.andy.recallify.content.dto.StoreScoreRequest;
import com.andy.recallify.content.service.SetScoreService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(path = "api/score")
public class ScoreController {

    private final SetScoreService setScoreService;

    public ScoreController(SetScoreService setScoreService) {
        this.setScoreService = setScoreService;
    }

    @PostMapping("/store")
    public ResponseEntity<?> storeScore(@RequestBody StoreScoreRequest request, @AuthenticationPrincipal String email) {
        try {
            setScoreService.store(request.setId(), request.score(), email);
            return ResponseEntity.ok().build();
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("get/{setId}")
    public ResponseEntity<?> getScore(@PathVariable("setId") String setId, @AuthenticationPrincipal String email) {
        try {
            List<Map<String, Serializable>> result = setScoreService.scores(setId, email).stream()
                    .map(s -> Map.<String, Serializable>of(
                            "score", s.score(),
                            "takenAt", s.takenAt()
                    ))
                    .toList();
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }
}
