package com.andy.recallify.features.set.controller;

import com.andy.recallify.features.set.dto.CreateFolderRequest;
import com.andy.recallify.features.set.dto.EditFolderRequest;
import com.andy.recallify.features.set.dto.FolderDto;
import com.andy.recallify.features.set.dto.MoveSetFolderRequest;
import com.andy.recallify.features.set.dto.SetDto;
import com.andy.recallify.features.set.service.FolderService;
import com.andy.recallify.shared.security.JwtUtil;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(path = "api/folder")
public class FolderController {
    private final FolderService folderService;
    private final JwtUtil jwtUtil;

    public FolderController(FolderService folderService, JwtUtil jwtUtil) {
        this.folderService = folderService;
        this.jwtUtil = jwtUtil;
    }

    @PostMapping("/create")
    public ResponseEntity<?> createFolder(
            @RequestBody CreateFolderRequest request,
            @RequestHeader("Authorization") String authHeader
    ) {
        try {
            String email = extractEmail(authHeader);
            Long folderId = folderService.createFolder(request.title(), request.isPublic(), email);
            return ResponseEntity.ok(Map.of("id", folderId));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("/my")
    public ResponseEntity<?> getMyFolders(@RequestHeader("Authorization") String authHeader) {
        try {
            String email = extractEmail(authHeader);
            List<FolderDto> folders = folderService.getMyFolders(email);
            return ResponseEntity.ok(folders);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @PostMapping("/edit")
    public ResponseEntity<?> editFolder(
            @RequestBody EditFolderRequest request,
            @RequestHeader("Authorization") String authHeader
    ) {
        try {
            String email = extractEmail(authHeader);
            folderService.editFolder(request.folderId(), request.title(), request.isPublic(), email);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @DeleteMapping("/delete/{folderId}")
    public ResponseEntity<?> deleteFolder(
            @PathVariable Long folderId,
            @RequestHeader("Authorization") String authHeader
    ) {
        try {
            String email = extractEmail(authHeader);
            folderService.deleteFolder(folderId, email);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @PostMapping("/moveSet")
    public ResponseEntity<?> moveSetToFolder(
            @RequestBody MoveSetFolderRequest request,
            @RequestHeader("Authorization") String authHeader
    ) {
        try {
            String email = extractEmail(authHeader);
            folderService.moveSetToFolder(request.setId(), request.folderId(), email);
            return ResponseEntity.ok().build();
        } catch (SecurityException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Error: " + e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("/{folderId}/sets")
    public ResponseEntity<?> getSetsInFolder(
            @PathVariable Long folderId,
            @RequestHeader("Authorization") String authHeader
    ) {
        try {
            String email = extractEmail(authHeader);
            List<SetDto> sets = folderService.getSetsInFolder(folderId, email);
            return ResponseEntity.ok(sets);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    private String extractEmail(String authHeader) {
        String token = authHeader.replace("Bearer ", "");
        return jwtUtil.extractEmail(token);
    }
}
