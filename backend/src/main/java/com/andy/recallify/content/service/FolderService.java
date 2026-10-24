package com.andy.recallify.content.service;

import com.andy.recallify.content.dto.FolderDto;
import com.andy.recallify.content.dto.SetDto;
import com.andy.recallify.content.model.Folder;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.FlashcardRepository;
import com.andy.recallify.content.repository.FolderRepository;
import com.andy.recallify.content.repository.McqRepository;
import com.andy.recallify.content.repository.SetRepository;
import com.andy.recallify.identity.api.IdentityUserLookup;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class FolderService {

    private final FolderRepository folderRepository;
    private final SetRepository setRepository;
    private final IdentityUserLookup identityUserLookup;
    private final McqRepository mcqRepository;
    private final FlashcardRepository flashcardRepository;
    private final SetService setService;

    public FolderService(
            FolderRepository folderRepository,
            SetRepository setRepository,
            IdentityUserLookup identityUserLookup,
            McqRepository mcqRepository,
            FlashcardRepository flashcardRepository,
            SetService setService
    ) {
        this.folderRepository = folderRepository;
        this.setRepository = setRepository;
        this.identityUserLookup = identityUserLookup;
        this.mcqRepository = mcqRepository;
        this.flashcardRepository = flashcardRepository;
        this.setService = setService;
    }

    private Long requireUserId(String email) {
        return identityUserLookup.requireIdByEmail(email);
    }

    @Transactional
    public Long createFolder(String title, Boolean isPublic, String email) {
        Long userId = requireUserId(email);

        String normalizedTitle = validateFolderTitle(title, userId, null, "Folder title is required.");

        Folder folder = new Folder();
        folder.setUserId(userId);
        folder.setTitle(normalizedTitle);
        folder.setPublic(Boolean.TRUE.equals(isPublic));
        folderRepository.save(folder);
        return folder.getId();
    }

    @Transactional(readOnly = true)
    public List<FolderDto> getMyFolders(String email) {
        Long userId = requireUserId(email);

        List<Folder> folders = folderRepository.findAllByUserIdOrderByCreatedAtDesc(userId);
        if (folders.isEmpty()) {
            return List.of();
        }

        List<Long> folderIds = folders.stream().map(Folder::getId).toList();
        List<Set> sets = setRepository.findAllByUserId(userId).stream()
                .filter(set -> set.getFolder() != null && folderIds.contains(set.getFolder().getId()))
                .toList();

        List<Long> setIds = sets.stream().map(Set::getId).toList();
        Map<Long, Long> mcqCountsBySet = setIds.isEmpty()
                ? Collections.emptyMap()
                : SetService.countBySetId(mcqRepository.countMcqsGroupedBySetIds(setIds));
        Map<Long, Long> flashCountsBySet = setIds.isEmpty()
                ? Collections.emptyMap()
                : SetService.countBySetId(flashcardRepository.countFlashcardsGroupedBySetIds(setIds));

        Map<Long, int[]> folderTypeCounts = new HashMap<>();
        for (Set set : sets) {
            long mcqCount = mcqCountsBySet.getOrDefault(set.getId(), 0L);
            long flashCount = flashCountsBySet.getOrDefault(set.getId(), 0L);
            int[] counts = folderTypeCounts.computeIfAbsent(set.getFolder().getId(), ignored -> new int[]{0, 0});
            if (mcqCount >= flashCount) {
                counts[0] += 1;
            } else {
                counts[1] += 1;
            }
        }

        return folders.stream()
                .map(folder -> {
                    int[] counts = folderTypeCounts.getOrDefault(folder.getId(), new int[]{0, 0});
                    return new FolderDto(
                            folder.getId(),
                            folder.getPublicId() != null ? folder.getPublicId().toString() : null,
                            folder.getTitle(),
                            folder.isPublic(),
                            counts[0],
                            counts[1]);
                })
                .toList();
    }

    @Transactional
    public void editFolder(Long folderId, String title, Boolean isPublic, String email) {
        if (folderId == null) {
            throw new IllegalArgumentException("Folder id is required.");
        }

        Long userId = requireUserId(email);

        Folder folder = folderRepository.findByIdAndUserId(folderId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Folder not found"));

        if (title != null) {
            String normalizedTitle = validateFolderTitle(title, userId, folder, "Folder title cannot be empty.");
            folder.setTitle(normalizedTitle);
        }

        if (isPublic != null) {
            folder.setPublic(isPublic);
        }
    }

    @Transactional
    public void deleteFolder(Long folderId, String email) {
        if (folderId == null) {
            throw new IllegalArgumentException("Folder id is required.");
        }

        Long userId = requireUserId(email);

        int deleted = folderRepository.deleteOwnedFolder(folderId, userId);
        if (deleted == 0) {
            throw new IllegalArgumentException("Folder not found");
        }
    }

    @Transactional
    public void moveSetToFolder(Long setId, Long folderId, String email) {
        if (setId == null) {
            throw new IllegalArgumentException("Set id is required.");
        }
        Set set = setRepository.findById(setId)
                .orElseThrow(() -> new IllegalArgumentException("Set not found"));
        setService.assertSetOwner(set, email);

        if (folderId == null) {
            throw new IllegalArgumentException("Folder id is required.");
        }

        Long userId = requireUserId(email);

        Folder folder = folderRepository.findByIdAndUserId(folderId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Folder not found"));
        set.setFolder(folder);
    }

    @Transactional(readOnly = true)
    public List<SetDto> getSetsInFolder(Long folderId, String email) {
        if (folderId == null) {
            throw new IllegalArgumentException("Folder id is required.");
        }

        Long userId = requireUserId(email);

        folderRepository.findByIdAndUserId(folderId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Folder not found"));
        return setService.buildSetSummaries(setRepository.findAllByFolderIdAndUserId(folderId, userId), ignored -> true);
    }

    private String validateFolderTitle(String title, Long userId, Folder currentFolder, String emptyTitleMessage) {
        String normalizedTitle = title == null ? "" : title.trim();
        if (normalizedTitle.isBlank()) {
            throw new IllegalArgumentException(emptyTitleMessage);
        }
        boolean unchanged = currentFolder != null && normalizedTitle.equals(currentFolder.getTitle());
        if (!unchanged && folderRepository.existsByTitleAndUserId(normalizedTitle, userId)) {
            throw new IllegalArgumentException("You already have a folder with this title.");
        }
        return normalizedTitle;
    }
}
