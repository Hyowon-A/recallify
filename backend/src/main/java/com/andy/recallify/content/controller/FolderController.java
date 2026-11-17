package com.andy.recallify.content.controller;

import com.andy.recallify.content.dto.CreateFolderRequest;
import com.andy.recallify.content.dto.EditFolderRequest;
import com.andy.recallify.content.dto.FolderDto;
import com.andy.recallify.content.dto.SetDto;
import com.andy.recallify.content.service.FolderService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
    public Map<String, Long> createFolder(@RequestBody CreateFolderRequest request, @AuthenticationPrincipal Long userId) {
        return Map.of("id", folderService.createFolder(request.title(), request.isPublic(), userId));
    }

    @GetMapping("/my")
    public List<FolderDto> getMyFolders(@AuthenticationPrincipal Long userId) {
        return folderService.getMyFolders(userId);
    }

    @PostMapping("/edit")
    public ResponseEntity<?> editFolder(@RequestBody EditFolderRequest request, @AuthenticationPrincipal Long userId) {
        folderService.editFolder(request.folderId(), request.title(), request.isPublic(), userId);
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/delete/{folderId}")
    public ResponseEntity<?> deleteFolder(@PathVariable Long folderId, @AuthenticationPrincipal Long userId) {
        folderService.deleteFolder(folderId, userId);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{folderId}/sets")
    public List<SetDto> getSetsInFolder(@PathVariable Long folderId, @AuthenticationPrincipal Long userId) {
        return folderService.getSetsInFolder(folderId, userId);
    }
}
