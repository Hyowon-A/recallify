package com.andy.recallify.study.controller;

import com.andy.recallify.study.model.McqScore;
import com.andy.recallify.study.dto.ScoreDto;
import com.andy.recallify.study.service.ScoreService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(path="api/score")
public class ScoreController {

    private final ScoreService scoreService;

    @Autowired
    public ScoreController(ScoreService scoreService) {
        this.scoreService = scoreService;
    }

    @PostMapping("/store")
    public ResponseEntity<?> storeScore(@RequestBody ScoreDto dto, @AuthenticationPrincipal String email) {
        try {
            scoreService.store(dto, email);
            return ResponseEntity.ok().build();
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Forbidden");
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("get/{setId}")
    public ResponseEntity<?> getScore(@PathVariable("setId") Long setId, @AuthenticationPrincipal String email) {
        try {
            List<McqScore> scores = scoreService.getScoresById(setId, email);
            List<Map<String, Serializable>> result = scores.stream()
                    .map(s -> Map.<String, Serializable>of(
                            "score", s.getScore(),
                            "takenAt", s.getTakenAt()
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
