package com.andy.recallify.content.controller;

import com.andy.recallify.content.dto.StoreScoreRequest;
import com.andy.recallify.content.service.SetScoreService;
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
    public ResponseEntity<?> storeScore(@RequestBody StoreScoreRequest request, @AuthenticationPrincipal Long userId) {
        setScoreService.store(request.setId(), request.score(), userId);
        return ResponseEntity.ok().build();
    }

    @GetMapping("get/{setId}")
    public List<Map<String, Serializable>> getScore(@PathVariable("setId") String setId, @AuthenticationPrincipal Long userId) {
        return setScoreService.scores(setId, userId).stream()
                .map(s -> Map.<String, Serializable>of("score", s.score(), "takenAt", s.takenAt()))
                .toList();
    }
}
