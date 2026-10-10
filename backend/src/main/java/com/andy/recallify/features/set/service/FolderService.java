package com.andy.recallify.features.set.service;

import com.andy.recallify.features.set.dto.FolderDto;
import com.andy.recallify.features.set.dto.SetDto;
import com.andy.recallify.features.set.model.Folder;
import com.andy.recallify.features.set.model.Set;
import com.andy.recallify.features.set.repository.FlashcardRepository;
import com.andy.recallify.features.set.repository.FolderRepository;
import com.andy.recallify.features.set.repository.McqRepository;
import com.andy.recallify.features.set.repository.SetRepository;
import com.andy.recallify.features.user.repository.UserRepository;
import com.andy.recallify.features.user.model.User;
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
    private final UserRepository userRepository;
    private final McqRepository mcqRepository;
    private final FlashcardRepository flashcardRepository;
    private final SetService setService;

    public FolderService(
            FolderRepository folderRepository,
            SetRepository setRepository,
            UserRepository userRepository,
            McqRepository mcqRepository,
            FlashcardRepository flashcardRepository,
            SetService setService
    ) {
        this.folderRepository = folderRepository;
        this.setRepository = setRepository;
        this.userRepository = userRepository;
        this.mcqRepository = mcqRepository;
        this.flashcardRepository = flashcardRepository;
        this.setService = setService;
    }

    @Transactional(readOnly = true)
    public List<FolderDto> getMyFolders(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        List<Folder> folders = folderRepository.findAllByUserOrderByCreatedAtDesc(user);
        if (folders.isEmpty()) {
            return List.of();
        }

        List<Long> folderIds = folders.stream().map(Folder::getId).toList();
        List<Set> sets = setRepository.findAllByUser(user).stream()
                .filter(set -> set.getFolder() != null && folderIds.contains(set.getFolder().getId()))
                .toList();

        Map<Long, Long> mcqCountsBySet = sets.isEmpty()
                ? Collections.emptyMap()
                : countBySetId(mcqRepository.countMcqsGroupedBySetIds(sets.stream().map(Set::getId).toList()));
        Map<Long, Long> flashCountsBySet = sets.isEmpty()
                ? Collections.emptyMap()
                : countBySetId(flashcardRepository.countFlashcardsGroupedBySetIds(sets.stream().map(Set::getId).toList()));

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
    public Long createFolder(String title, Boolean isPublic, String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        String normalizedTitle = title == null ? "" : title.trim();
        if (normalizedTitle.isBlank()) {
            throw new IllegalArgumentException("Folder title is required.");
        }
        if (folderRepository.existsByTitleAndUser(normalizedTitle, user)) {
            throw new IllegalArgumentException("You already have a folder with this title.");
        }

        Folder folder = new Folder();
        folder.setUser(user);
        folder.setTitle(normalizedTitle);
        folder.setPublic(Boolean.TRUE.equals(isPublic));
        folderRepository.save(folder);
        return folder.getId();
    }

    @Transactional
    public void editFolder(Long folderId, String title, Boolean isPublic, String email) {
        if (folderId == null) {
            throw new IllegalArgumentException("Folder id is required.");
        }
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        Folder folder = folderRepository.findByIdAndUser(folderId, user)
                .orElseThrow(() -> new IllegalArgumentException("Folder not found"));

        if (title != null) {
            String normalizedTitle = title.trim();
            if (normalizedTitle.isBlank()) {
                throw new IllegalArgumentException("Folder title cannot be empty.");
            }
            if (!normalizedTitle.equals(folder.getTitle()) && folderRepository.existsByTitleAndUser(normalizedTitle, user)) {
                throw new IllegalArgumentException("You already have a folder with this title.");
            }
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
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        int deleted = folderRepository.deleteOwnedFolder(folderId, user.getId());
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

        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        Folder folder = folderRepository.findByIdAndUser(folderId, user)
                .orElseThrow(() -> new IllegalArgumentException("Folder not found"));
        set.setFolder(folder);
    }

    @Transactional(readOnly = true)
    public List<SetDto> getSetsInFolder(Long folderId, String email) {
        if (folderId == null) {
            throw new IllegalArgumentException("Folder id is required.");
        }
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        folderRepository.findByIdAndUser(folderId, user)
                .orElseThrow(() -> new IllegalArgumentException("Folder not found"));

        return setService.buildSetSummaries(setRepository.findAllByFolderIdAndUser(folderId, user), ignored -> true);
    }

    private Map<Long, Long> countBySetId(List<Object[]> rows) {
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : rows) {
            if (row == null || row.length < 2 || row[0] == null || row[1] == null) {
                continue;
            }
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }
}
