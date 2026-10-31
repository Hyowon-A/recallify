package com.andy.recallify.content.service;

import com.andy.recallify.content.dto.SetStatsDto;
import com.andy.recallify.content.model.*;
import com.andy.recallify.content.dto.EditSetRequest;
import com.andy.recallify.content.dto.SetDto;
import com.andy.recallify.content.repository.*;
import com.andy.recallify.identity.api.IdentityUserLookup;
import com.andy.recallify.study.api.StudyItemProgress;
import com.andy.recallify.study.api.StudyKind;
import com.andy.recallify.study.api.StudyProgressApi;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class SetService {

    private final SetRepository setRepository;
    private final FolderRepository folderRepository;
    private final IdentityUserLookup identityUserLookup;
    private final McqRepository mcqRepository;
    private final FlashcardRepository flashcardRepository;
    private final StudyProgressApi studyProgressApi;

    @Autowired
    public SetService(SetRepository setRepository, FolderRepository folderRepository, IdentityUserLookup identityUserLookup, McqRepository mcqRepository, FlashcardRepository flashcardRepository, StudyProgressApi studyProgressApi) {
        this.setRepository = setRepository;
        this.folderRepository = folderRepository;
        this.identityUserLookup = identityUserLookup;
        this.mcqRepository = mcqRepository;
        this.flashcardRepository = flashcardRepository;
        this.studyProgressApi = studyProgressApi;
    }

    public String createSet(String mcqSetTitle, boolean isPublic, Long folderId, String email) {
        Long userId = requireUserId(email);
        String normalizedTitle = mcqSetTitle == null ? "" : mcqSetTitle.trim();
        if (normalizedTitle.isBlank()) {
            throw new IllegalArgumentException("Set title is required.");
        }
        if (setRepository.existsByTitleAndUserId(normalizedTitle, userId)) {
            throw new IllegalArgumentException("You already have a set with this title.");
        }
        Set set = new Set();
        set.setUserId(userId);
        set.setTitle(normalizedTitle);
        set.setPublic(isPublic);
        set.setFolder(resolveOwnedFolder(userId, folderId));
        setRepository.save(set);
        return set.getPublicId().toString();
    }

    @Transactional(readOnly = true)
    public List<SetDto> getMySets(String email) {
        Long userId = requireUserId(email);

        return buildSetSummaries(setRepository.findAllByUserId(userId), ignored -> true);
    }

    @Transactional(readOnly = true)
    public List<SetDto> getPublicSets(String email) {
        Long userId = requireUserId(email);

        return buildSetSummaries(setRepository.findAllByIsPublicTrue(), set -> Objects.equals(set.getUserId(), userId));
    }

    @Transactional(readOnly = true)
    public SetDto getSetById(String id, String requesterEmail) {
        // Metadata is where old /sets/{numericId} bookmarks land; the frontend then
        // redirects to the UUID URL, so only this lookup still accepts numeric ids.
        Set set = ContentSetLookupService.parsePublicId(id)
                .flatMap(setRepository::findByPublicId)
                .or(() -> ContentSetLookupService.parseLegacyId(id).flatMap(setRepository::findById))
                .orElseThrow(() -> new IllegalArgumentException("Set not found"));
        boolean isOwner = isOwner(set, requesterEmail);
        if (!set.isPublic() && !isOwner) {
            throw new IllegalArgumentException("Set not found");
        }

        return buildSetSummaries(List.of(set), ignored -> isOwner).get(0);
    }

    @Transactional
    public void deleteSetById(String id, String email) {
        Set set = findSet(id);
        assertSetOwner(set, email);
        studyProgressApi.deleteSet(set.getId(), mcqRepository.findBySetId(set.getId()).stream().map(Mcq::getId).toList(),
                flashcardRepository.findBySetId(set.getId()).stream().map(Flashcard::getId).toList());
        setRepository.delete(set);
    }

    @Transactional
    public void editSet(EditSetRequest req, String email) {
        Set set = findSet(req.setId());
        assertSetOwner(set, email);

        // Conditionally update only if value is provided
        if (req.title() != null && !req.title().trim().isEmpty()) {
            set.setTitle(req.title().trim());
        }

        if (req.isPublic() != null) {
            set.setPublic(req.isPublic());
        }

        if (req.deletedIds() != null) {
            if (!"MCQ".equals(req.type()) && !"FLASHCARD".equals(req.type())) {
                throw new IllegalArgumentException("Invalid set content type");
            }
            for (Long qid : req.deletedIds()) {
                if ("MCQ".equals(req.type())) {
                    if (!mcqRepository.existsByIdAndSetId(qid, set.getId())) {
                        throw new SecurityException("MCQ does not belong to this set");
                    }
                    studyProgressApi.delete(StudyKind.MCQ, List.of(qid));
                    mcqRepository.deleteById(qid);
                }
                if ("FLASHCARD".equals(req.type())) {
                    if (!flashcardRepository.existsByIdAndSetId(qid, set.getId())) {
                        throw new SecurityException("Flashcard does not belong to this set");
                    }
                    studyProgressApi.delete(StudyKind.FLASHCARD, List.of(qid));
                    flashcardRepository.deleteById(qid);
                }
            }
        }
    }

    @Transactional
    public String copySet(String sourceSetId, Long folderId, String email) {
        Set sourceSet = findSet(sourceSetId);
        if (!sourceSet.isPublic() && !isOwner(sourceSet, email)) {
            throw new IllegalArgumentException("Set not found");
        }

        Long userId = requireUserId(email);
        Folder folder = resolveOwnedFolder(userId, folderId);

        // Create a new set for the user
        Set copy = new Set();
        copy.setUserId(userId);
        copy.setFolder(folder);
        copy.setTitle(sourceSet.getTitle() + " (Copy)");
        copy.setPublic(false);
        setRepository.save(copy);

        if (sourceSet.getMcqs() != null && !sourceSet.getMcqs().isEmpty()) {
            List<Long> copiedMcqIds = new java.util.ArrayList<>();
            sourceSet.getMcqs().forEach(mcq -> {
                Mcq newMcq = new Mcq();
                newMcq.setQuestion(mcq.getQuestion());
                newMcq.setOption1(mcq.getOption1());
                newMcq.setExplanation1(mcq.getExplanation1());
                newMcq.setOption2(mcq.getOption2());
                newMcq.setExplanation2(mcq.getExplanation2());
                newMcq.setOption3(mcq.getOption3());
                newMcq.setExplanation3(mcq.getExplanation3());
                newMcq.setOption4(mcq.getOption4());
                newMcq.setExplanation4(mcq.getExplanation4());
                newMcq.setAnswer(mcq.getAnswer());
                newMcq.setSet(copy);
                mcqRepository.save(newMcq);
                copiedMcqIds.add(newMcq.getId());

            });
            studyProgressApi.initialize(StudyKind.MCQ, copiedMcqIds);
        }

        if (sourceSet.getFlashcards() != null && !sourceSet.getFlashcards().isEmpty()) {
            List<Long> copiedFlashcardIds = new java.util.ArrayList<>();
            sourceSet.getFlashcards().forEach(card -> {
                Flashcard newCard = new Flashcard();
                newCard.setFront(card.getFront());
                newCard.setBack(card.getBack());
                newCard.setSet(copy);
                flashcardRepository.save(newCard);
                copiedFlashcardIds.add(newCard.getId());

            });
            studyProgressApi.initialize(StudyKind.FLASHCARD, copiedFlashcardIds);
        }

        return copy.getPublicId().toString();
    }

    List<SetDto> buildSetSummaries(List<Set> sets, Function<Set, Boolean> isOwnerResolver) {
        if (sets.isEmpty()) {
            return List.of();
        }

        List<Long> setIds = sets.stream().map(Set::getId).toList();
        Map<Long, Long> mcqCounts = countBySetId(mcqRepository.countMcqsGroupedBySetIds(setIds));
        Map<Long, Long> flCounts = countBySetId(flashcardRepository.countFlashcardsGroupedBySetIds(setIds));

        Map<Long, List<Long>> mcqIdsBySet = mcqRepository.findAllBySetIdIn(setIds).stream()
                .collect(Collectors.groupingBy(m -> m.getSet().getId(), Collectors.mapping(Mcq::getId, Collectors.toList())));
        Map<Long, List<Long>> flashcardIdsBySet = flashcardRepository.findAllBySetIdIn(setIds).stream()
                .collect(Collectors.groupingBy(f -> f.getSet().getId(), Collectors.mapping(Flashcard::getId, Collectors.toList())));
        Map<Long, StudyItemProgress> mcqProgress = studyProgressApi.progress(StudyKind.MCQ, mcqIdsBySet.values().stream().flatMap(List::stream).toList());
        Map<Long, StudyItemProgress> flashcardProgress = studyProgressApi.progress(StudyKind.FLASHCARD, flashcardIdsBySet.values().stream().flatMap(List::stream).toList());

        return sets.stream()
                .map(set -> toSetDto(
                        set,
                        isOwnerResolver.apply(set),
                        mcqCounts.get(set.getId()),
                        flCounts.get(set.getId()),
                        statsFor(mcqIdsBySet.get(set.getId()), set.getId(), mcqProgress),
                        statsFor(flashcardIdsBySet.get(set.getId()), set.getId(), flashcardProgress)))
                .toList();
    }

    private SetStatsDto statsFor(List<Long> ids, Long setId, Map<Long, StudyItemProgress> progress) {
        long newC = 0, learn = 0, due = 0;
        for (Long id : ids == null ? List.<Long>of() : ids) {
            StudyItemProgress item = progress.get(id);
            if (item == null) continue;
            switch (item.state()) {
                case "newC" -> newC++;
                case "learn" -> learn++;
                case "due" -> due++;
            }
        }
        return new SetStatsDto(setId, newC, learn, due);
    }

    static Map<Long, Long> countBySetId(List<Object[]> rows) {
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

    private SetDto toSetDto(
            Set set,
            boolean isOwner,
            Long mcqCount,
            Long flashcardCount,
            SetStatsDto mcqStats,
            SetStatsDto flashStats
    ) {
        String id = set.getPublicId().toString();
        int mcq = Math.toIntExact(mcqCount != null ? mcqCount : 0);
        int fl = Math.toIntExact(flashcardCount != null ? flashcardCount : 0);

        String type = (mcq >= fl) ? "MCQ" : "FLASHCARD"; // tie → MCQ
        int count = type.equals("MCQ") ? mcq : fl;

        SetStatsDto stats = type.equals("MCQ") ? mcqStats : flashStats;
        int newC = stats != null ? Math.toIntExact(stats.newC()) : 0;
        int learn = stats != null ? Math.toIntExact(stats.learn()) : 0;
        int due = stats != null ? Math.toIntExact(stats.due()) : 0;

        boolean canSeeFolder = isOwner || (set.getFolder() != null && set.getFolder().isPublic());
        Long folderId = canSeeFolder && set.getFolder() != null ? set.getFolder().getId() : null;
        String folderTitle = canSeeFolder && set.getFolder() != null ? set.getFolder().getTitle() : null;
        String folderPublicId = canSeeFolder && set.getFolder() != null
                ? set.getFolder().getPublicId().toString()
                : null;
        return new SetDto(id, set.getTitle(), set.isPublic(), count, type, isOwner, newC, learn, due, folderId, folderTitle, folderPublicId);
    }

    private Folder resolveOwnedFolder(Long userId, Long folderId) {
        if (folderId == null) {
            throw new IllegalArgumentException("Folder id is required.");
        }
        return folderRepository.findByIdAndUserId(folderId, userId)
                .orElseThrow(() -> new IllegalArgumentException("Folder not found"));
    }

    private Set findSet(String publicId) {
        return ContentSetLookupService.parsePublicId(publicId)
                .flatMap(setRepository::findByPublicId)
                .orElseThrow(() -> new IllegalArgumentException("Set not found"));
    }

    void assertSetOwner(Set set, String email) {
        if (!isOwner(set, email)) {
            throw new SecurityException("Forbidden");
        }
    }

    private boolean isOwner(Set set, String email) {
        if (email == null) {
            return false;
        }
        try {
            return Objects.equals(set.getUserId(), requireUserId(email));
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private Long requireUserId(String email) {
        return identityUserLookup.requireIdByEmail(email);
    }
}
