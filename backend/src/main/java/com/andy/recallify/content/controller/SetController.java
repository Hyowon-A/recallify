package com.andy.recallify.content.controller;

import com.andy.recallify.content.dto.CopySetRequest;
import com.andy.recallify.content.dto.CreateSetRequest;
import com.andy.recallify.content.dto.EditSetRequest;
import com.andy.recallify.content.dto.SetDto;
import com.andy.recallify.content.service.SetService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(path="api/set")
public class SetController {

    private final SetService setService;


    @Autowired
    public SetController(SetService setService) {
        this.setService = setService;
    }

    @PostMapping("/create")
    public ResponseEntity<?> createSet(
            @RequestBody CreateSetRequest request,
            @AuthenticationPrincipal String email
    ) {
        try {
            String setId = setService.createSet(request.title(), request.isPublic(), request.folderId(), email);
            return ResponseEntity.ok().body(Map.of(
                    "id", setId
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("/my")
    public ResponseEntity<?> getMySets(@AuthenticationPrincipal String email) {
        try {
            List<SetDto> summaries = setService.getMySets(email);
            return ResponseEntity.ok(summaries);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("/public")
    public ResponseEntity<?> getPublicSets(@AuthenticationPrincipal String email) {
        try {
            List<SetDto> publicSets = setService.getPublicSets(email);
            return ResponseEntity.ok(publicSets);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("/meta/{setId}")
    public ResponseEntity<?> getSetMetadata(@PathVariable String setId, @AuthenticationPrincipal String email) {
        try {
            SetDto meta = setService.getSetById(setId, email);
            return ResponseEntity.ok(meta);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    @DeleteMapping("/delete/{setId}")
    public ResponseEntity<?> deleteSet(
            @PathVariable String setId,
            @AuthenticationPrincipal String email
    ) {
        try {
            setService.deleteSetById(setId, email);
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Error: " + e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
        return ResponseEntity.ok().build();
    }

    @PostMapping("/edit")
    public ResponseEntity<?> updateSet(
            @RequestBody EditSetRequest editSetRequest,
            @AuthenticationPrincipal String email
    ) {
        try {
            setService.editSet(editSetRequest, email);
            return ResponseEntity.ok().build();
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Error: " + e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @PostMapping("/copy/{sourceSetId}")
    public ResponseEntity<?> copySet(
            @PathVariable String sourceSetId,
            @RequestBody CopySetRequest request,
            @AuthenticationPrincipal String email
    ) {
        try {
            String newSetId = setService.copySet(sourceSetId, request.folderId(), email);
            return ResponseEntity.ok(Map.of("id", newSetId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        } catch  (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }
}
