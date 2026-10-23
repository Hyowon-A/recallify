package com.andy.recallify.content.controller;

import com.andy.recallify.content.dto.CreateFolderRequest;
import com.andy.recallify.content.dto.EditFolderRequest;
import com.andy.recallify.content.dto.FolderDto;
import com.andy.recallify.content.dto.MoveSetFolderRequest;
import com.andy.recallify.content.dto.SetDto;
import com.andy.recallify.content.service.FolderService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(path = "api/folder")
public class FolderController {
    private final FolderService folderService;

    public FolderController(FolderService folderService) {
        this.folderService = folderService;
    }

    @PostMapping("/create")
    public ResponseEntity<?> createFolder(
            @RequestBody CreateFolderRequest request,
            @AuthenticationPrincipal String email
    ) {
        try {
            Long folderId = folderService.createFolder(request.title(), request.isPublic(), email);
            return ResponseEntity.ok(Map.of("id", folderId));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @GetMapping("/my")
    public ResponseEntity<?> getMyFolders(@AuthenticationPrincipal String email) {
        try {
            List<FolderDto> folders = folderService.getMyFolders(email);
            return ResponseEntity.ok(folders);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @PostMapping("/edit")
    public ResponseEntity<?> editFolder(
            @RequestBody EditFolderRequest request,
            @AuthenticationPrincipal String email
    ) {
        try {
            folderService.editFolder(request.folderId(), request.title(), request.isPublic(), email);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @DeleteMapping("/delete/{folderId}")
    public ResponseEntity<?> deleteFolder(
            @PathVariable Long folderId,
            @AuthenticationPrincipal String email
    ) {
        try {
            folderService.deleteFolder(folderId, email);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }

    @PostMapping("/moveSet")
    public ResponseEntity<?> moveSetToFolder(
            @RequestBody MoveSetFolderRequest request,
            @AuthenticationPrincipal String email
    ) {
        try {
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
            @AuthenticationPrincipal String email
    ) {
        try {
            List<SetDto> sets = folderService.getSetsInFolder(folderId, email);
            return ResponseEntity.ok(sets);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Error: " + e.getMessage());
        }
    }
}
