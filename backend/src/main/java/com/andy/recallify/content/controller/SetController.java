package com.andy.recallify.content.controller;

import com.andy.recallify.content.dto.CopySetRequest;
import com.andy.recallify.content.dto.CreateSetRequest;
import com.andy.recallify.content.dto.EditSetRequest;
import com.andy.recallify.content.dto.SetDto;
import com.andy.recallify.content.service.SetService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(path="api/set")
public class SetController {

    private final SetService setService;

    public SetController(SetService setService) {
        this.setService = setService;
    }

    @PostMapping("/create")
    public Map<String, String> createSet(@RequestBody CreateSetRequest request, @AuthenticationPrincipal Long userId) {
        return Map.of("id", setService.createSet(request.title(), request.isPublic(), request.folderId(), userId));
    }

    @GetMapping("/my")
    public List<SetDto> getMySets(@AuthenticationPrincipal Long userId) {
        return setService.getMySets(userId);
    }

    @GetMapping("/meta/{setId}")
    public SetDto getSetMetadata(@PathVariable String setId, @AuthenticationPrincipal Long userId) {
        return setService.getSetById(setId, userId);
    }

    @DeleteMapping("/delete/{setId}")
    public ResponseEntity<?> deleteSet(@PathVariable String setId, @AuthenticationPrincipal Long userId) {
        setService.deleteSetById(setId, userId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/edit")
    public ResponseEntity<?> updateSet(@RequestBody EditSetRequest request, @AuthenticationPrincipal Long userId) {
        setService.editSet(request, userId);
        return ResponseEntity.ok().build();
    }

    @PostMapping("/copy/{sourceSetId}")
    public Map<String, String> copySet(@PathVariable String sourceSetId, @RequestBody CopySetRequest request, @AuthenticationPrincipal Long userId) {
        return Map.of("id", setService.copySet(sourceSetId, request.folderId(), userId));
    }
}
