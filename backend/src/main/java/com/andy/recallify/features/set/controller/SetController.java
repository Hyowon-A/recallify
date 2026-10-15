package com.andy.recallify.features.set.controller;

import com.andy.recallify.features.set.dto.CopySetRequest;
import com.andy.recallify.features.set.dto.CreateSetRequest;
import com.andy.recallify.features.set.dto.EditSetRequest;
import com.andy.recallify.features.set.dto.SetDto;
import com.andy.recallify.features.set.service.SetService;
import com.andy.recallify.shared.security.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(path="api/set")
public class SetController {

    private final SetService setService;

    private final JwtUtil jwtUtil;

    @Autowired
    public SetController(SetService setService, JwtUtil jwtUtil) {
        this.setService = setService;
        this.jwtUtil = jwtUtil;
    }

    @PostMapping("/create")
    public ResponseEntity<?> createSet(
            @RequestBody CreateSetRequest request,
            @RequestHeader("Authorization") String authHeader
    ) {
        try {
            String token = authHeader.replace("Bearer ", "");
            String email = jwtUtil.extractEmail(token);

            Long setId = setService.createSet(request.title(), request.isPublic(), request.folderId(), email);
            return ResponseEntity.ok().body(Map.of(
                    "id", setId
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("/my")
    public ResponseEntity<?> getMySets(@RequestHeader("Authorization") String authHeader) {
        try {
            String token = authHeader.replace("Bearer ", "");
            String email = jwtUtil.extractEmail(token);

            List<SetDto> summaries = setService.getMySets(email);
            return ResponseEntity.ok(summaries);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("/public")
    public ResponseEntity<?> getPublicSets(@RequestHeader("Authorization") String authHeader) {
        try {
            String token = authHeader.replace("Bearer ", "");
            String email = jwtUtil.extractEmail(token);

            List<SetDto> publicSets = setService.getPublicSets(email);
            return ResponseEntity.ok(publicSets);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("/meta/{setId}")
    public ResponseEntity<?> getSetMetadata(@PathVariable Long setId, @AuthenticationPrincipal String email) {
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
            @PathVariable Long setId,
            @RequestHeader("Authorization") String authHeader
    ) {
        try {
            String token = authHeader.replace("Bearer ", "");
            String email = jwtUtil.extractEmail(token);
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
            @RequestHeader("Authorization") String authHeader
    ) {
        try {
            String token = authHeader.replace("Bearer ", "");
            String email = jwtUtil.extractEmail(token);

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
            @PathVariable Long sourceSetId,
            @RequestBody CopySetRequest request,
            @RequestHeader("Authorization") String authHeader
    ) {
        try {
            String token = authHeader.replace("Bearer ", "");
            String email = jwtUtil.extractEmail(token);
            Long newSetId = setService.copySet(sourceSetId, request.folderId(), email);
            return ResponseEntity.ok(Map.of("id", newSetId));
        } catch  (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }
}
