package com.andy.recallify.content.service;

import com.andy.recallify.content.dto.EditSetRequest;
import com.andy.recallify.content.dto.SetStatsDto;
import com.andy.recallify.content.model.Flashcard;
import com.andy.recallify.content.model.Folder;
import com.andy.recallify.content.model.Mcq;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.FlashcardRepository;
import com.andy.recallify.content.repository.FolderRepository;
import com.andy.recallify.content.repository.McqRepository;
import com.andy.recallify.content.repository.SetRepository;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.api.IdentityUserLookup;
import com.andy.recallify.study.api.StudyItemProgress;
import com.andy.recallify.study.api.StudyKind;
import com.andy.recallify.study.api.StudyProgressApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SetServiceTest {
    @BeforeEach
    void defaultIdentityIdForOwnerFixture() {
        lenient().when(identityUserLookup.requireIdByEmail(org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(invocation -> {
                    String email = invocation.getArgument(0);
                    return email.equals("u@x") || email.equals("user@example.com") ? 1L : 2L;
                });
    }

    @Mock private SetRepository setRepository;
    @Mock private FolderRepository folderRepository;
    @Mock private IdentityUserLookup identityUserLookup;
    @Mock private McqRepository mcqRepository;
    @Mock private FlashcardRepository flashcardRepository;
    @Mock private StudyProgressApi studyProgressApi;
    @InjectMocks private SetService service;

    @Test
    void createSetTrimsTitleAndSavesWithOwnedFolder() {
        User user = user();
        Folder folder = folder(4L, user);
        when(identityUserLookup.requireIdByEmail("u@x")).thenReturn(user.getId());
        when(folderRepository.findByIdAndUserId(4L, user.getId())).thenReturn(Optional.of(folder));
        when(setRepository.save(any(Set.class))).thenAnswer(invocation -> {
            Set saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 8L);
            return saved;
        });

        assertThat(service.createSet("  Biology ", true, 4L, "u@x")).isNotBlank();
        verify(setRepository).save(argThat(set -> set.getTitle().equals("Biology")
                && set.isPublic() && set.getFolder() == folder));
    }

    @Test
    void createSetRejectsMissingUser() {
        when(identityUserLookup.requireIdByEmail("missing")).thenThrow(new IllegalArgumentException("User not found"));

        assertThatThrownBy(() -> service.createSet("Title", false, 1L, "missing"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
    }

    @Test
    void createSetRejectsBlankTitle() {
        when(identityUserLookup.requireIdByEmail("u@x")).thenReturn(user().getId());

        assertThatThrownBy(() -> service.createSet("  ", false, 1L, "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set title is required.");
    }

    @Test
    void createSetRejectsDuplicateTitle() {
        User user = user();
        when(identityUserLookup.requireIdByEmail("u@x")).thenReturn(user.getId());
        when(setRepository.existsByTitleAndUserId("Taken", user.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.createSet("Taken", false, 1L, "u@x"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("You already have a set with this title.");
    }

    @Test
    void createSetRequiresFolderId() {
        when(identityUserLookup.requireIdByEmail("u@x")).thenReturn(user().getId());

        assertThatThrownBy(() -> service.createSet("Title", false, null, "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Folder id is required.");
    }

    @Test
    void createSetRejectsFolderNotOwnedByUser() {
        User user = user();
        when(identityUserLookup.requireIdByEmail("u@x")).thenReturn(user.getId());
        when(folderRepository.findByIdAndUserId(9L, user.getId())).thenThrow(new IllegalArgumentException("Folder not found"));

        assertThatThrownBy(() -> service.createSet("Title", false, 9L, "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Folder not found");
    }

    @Test
    void getMySetsSummarizesOwnedSets() {
        User owner = userWithId(1L);
        Set owned = set(1L, owner, folder(1L, owner));
        stubSetSummary(1L, List.of(owned), 3L, 1L,
                List.of(new SetStatsDto(1L, 2L, 1L, 0L)),
                List.of(new SetStatsDto(1L, 1L, 0L, 2L)));
        when(identityUserLookup.requireIdByEmail("u@x")).thenReturn(owner.getId());
        when(setRepository.findAllByUserId(owner.getId())).thenReturn(List.of(owned));

        assertThat(service.getMySets("u@x")).singleElement().satisfies(dto -> {
            assertThat(dto.count()).isEqualTo(3);
            assertThat(dto.type()).isEqualTo("MCQ");
            assertThat(dto.newC()).isEqualTo(2);
            assertThat(dto.isOwner()).isTrue();
        });
    }

    @Test
    void getMySetsReturnsEmptyWhenUserHasNoSets() {
        User owner = user();
        when(identityUserLookup.requireIdByEmail("u@x")).thenReturn(owner.getId());
        when(setRepository.findAllByUserId(owner.getId())).thenReturn(List.of());

        assertThat(service.getMySets("u@x")).isEmpty();
    }

    @Test
    void getMySetsRejectsMissingUser() {
        when(identityUserLookup.requireIdByEmail("missing")).thenThrow(new IllegalArgumentException("User not found"));

        assertThatThrownBy(() -> service.getMySets("missing"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
    }

    @Test
    void getPublicSetsMarksViewerAsOwner() {
        User owner = userWithId(1L);
        Set shared = set(2L, owner, folder(3L, owner));
        stubSetSummary(2L, List.of(shared), 2L, 1L, List.of(), List.of());
        when(identityUserLookup.requireIdByEmail("u@x")).thenReturn(owner.getId());
        when(setRepository.findAllByIsPublicTrue()).thenReturn(List.of(shared));

        assertThat(service.getPublicSets("u@x")).singleElement()
                .satisfies(dto -> assertThat(dto.isOwner()).isTrue());
    }

    @Test
    void getPublicSetsHidesPrivateFolderFromNonOwnerAndUsesLargerContentCount() {
        User viewer = userWithId(2L);
        User owner = userWithId(1L);
        Set shared = set(2L, owner, folder(3L, owner));
        stubSetSummary(2L, List.of(shared), 1L, 2L, List.of(), List.of());
        when(identityUserLookup.requireIdByEmail("u@x")).thenReturn(viewer.getId());
        when(setRepository.findAllByIsPublicTrue()).thenReturn(List.of(shared));

        assertThat(service.getPublicSets("u@x")).singleElement().satisfies(dto -> {
            assertThat(dto.isOwner()).isFalse();
            assertThat(dto.type()).isEqualTo("FLASHCARD");
            assertThat(dto.folderId()).isNull();
        });
    }

    @Test
    void getPublicSetsRejectsMissingUser() {
        when(identityUserLookup.requireIdByEmail("missing")).thenThrow(new IllegalArgumentException("User not found"));

        assertThatThrownBy(() -> service.getPublicSets("missing"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
    }

    @Test
    void getSetByIdMapsContentCountsAndMissingStatsToZero() {
        Set set = set(5L, user(), folder(1L, user()));
        when(setRepository.findById(5L)).thenReturn(Optional.of(set));
        when(mcqRepository.countMcqsGroupedBySetIds(List.of(5L))).thenReturn(List.<Object[]>of(new Object[]{5L, 1L}));
        when(flashcardRepository.countFlashcardsGroupedBySetIds(List.of(5L))).thenReturn(List.<Object[]>of(new Object[]{5L, 2L}));
        when(mcqRepository.findAllBySetIdIn(List.of(5L))).thenReturn(List.of());
        when(flashcardRepository.findAllBySetIdIn(List.of(5L))).thenReturn(List.of());
        when(studyProgressApi.progress(StudyKind.MCQ, List.of())).thenReturn(Map.of());
        when(studyProgressApi.progress(StudyKind.FLASHCARD, List.of())).thenReturn(Map.of());

        assertThat(service.getSetById("5", "u@x")).satisfies(dto -> {
            assertThat(dto.count()).isEqualTo(2);
            assertThat(dto.type()).isEqualTo("FLASHCARD");
            assertThat(dto.newC()).isZero();
            assertThat(dto.learn()).isZero();
            assertThat(dto.due()).isZero();
        });
    }

    @Test
    void getSetByIdRejectsMissingSet() {
        when(setRepository.findById(6L)).thenThrow(new IllegalArgumentException("Set not found"));

        assertThatThrownBy(() -> service.getSetById("6", "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
    }

    @Test
    void getSetByIdAllowsOwnerToReadPrivateSetAndFolderMetadata() {
        User owner = user();
        Folder folder = folder(1L, owner);
        Set set = set(5L, owner, folder);
        set.setPublic(false);
        when(setRepository.findById(5L)).thenReturn(Optional.of(set));

        assertThat(service.getSetById("5", "u@x")).satisfies(dto -> {
            assertThat(dto.isOwner()).isTrue();
            assertThat(dto.folderId()).isEqualTo(1L);
            assertThat(dto.folderTitle()).isEqualTo("Folder");
        });
    }

    @Test
    void getSetByIdHidesPrivateSetFromOtherUsers() {
        Set set = set(5L, user(), folder(1L, user()));
        set.setPublic(false);
        when(setRepository.findById(5L)).thenReturn(Optional.of(set));

        assertThatThrownBy(() -> service.getSetById("5", "other@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
        verifyNoSetMetadataLookups();
    }

    @Test
    void getSetByIdAllowsPublicSetButHidesPrivateParentFolderFromOtherUsers() {
        User owner = user();
        Set set = set(5L, owner, folder(1L, owner));
        when(setRepository.findById(5L)).thenReturn(Optional.of(set));

        assertThat(service.getSetById("5", "other@x")).satisfies(dto -> {
            assertThat(dto.isOwner()).isFalse();
            assertThat(dto.folderId()).isNull();
            assertThat(dto.folderTitle()).isNull();
            assertThat(dto.folderPublicId()).isNull();
        });
    }

    private void verifyNoSetMetadataLookups() {
        verify(mcqRepository, never()).countMcqsGroupedBySetIds(anyList());
        verify(flashcardRepository, never()).countFlashcardsGroupedBySetIds(anyList());
        verify(studyProgressApi, never()).progress(eq(StudyKind.MCQ), anyList());
        verify(studyProgressApi, never()).progress(eq(StudyKind.FLASHCARD), anyList());
    }

    @Test
    void deleteSetDeletesOwnedSet() {
        Set set = set(1L, user(), null);
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(set));

        service.deleteSetById(uuid(1).toString(), "u@x");

        verify(setRepository).delete(set);
    }

    @Test
    void deleteSetRejectsNonOwner() {
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(set(1L, user(), null)));

        assertThatThrownBy(() -> service.deleteSetById(uuid(1).toString(), "other"))
                .isInstanceOf(SecurityException.class).hasMessage("Forbidden");
    }

    @Test
    void deleteSetRejectsMissingSet() {
        when(setRepository.findByPublicId(uuid(2))).thenThrow(new IllegalArgumentException("Set not found"));

        assertThatThrownBy(() -> service.deleteSetById(uuid(2).toString(), "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
    }

    @Test
    void deleteSetRejectsLegacyNumericIdAndMalformedInput() {
        assertThatThrownBy(() -> service.deleteSetById("1", "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
        assertThatThrownBy(() -> service.deleteSetById(null, "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
        verify(setRepository, never()).findById(any());
    }

    @Test
    void deleteSetRejectsNullEmail() {
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(set(1L, user(), null)));

        assertThatThrownBy(() -> service.deleteSetById(uuid(1).toString(), null))
                .isInstanceOf(SecurityException.class).hasMessage("Forbidden");
    }

    @Test
    void editSetTrimsTitleAndUpdatesVisibility() {
        Set set = set(1L, user(), null);
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(set));

        service.editSet(new EditSetRequest(uuid(1).toString(), " New ", null, true, null), "u@x");

        assertThat(set.getTitle()).isEqualTo("New");
        assertThat(set.isPublic()).isTrue();
    }

    @Test
    void editSetSkipsBlankTitleAndUnspecifiedVisibility() {
        Set set = set(1L, user(), null);
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(set));

        service.editSet(new EditSetRequest(uuid(1).toString(), "  ", null, null, null), "u@x");

        assertThat(set.getTitle()).isEqualTo("Set");
        assertThat(set.isPublic()).isTrue();
    }

    @Test
    void editSetDeletesOwnedMcq() {
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(set(1L, user(), null)));
        when(mcqRepository.existsByIdAndSetId(7L, 1L)).thenReturn(true);

        service.editSet(new EditSetRequest(uuid(1).toString(), null, "MCQ", null, List.of(7L)), "u@x");

        verify(mcqRepository).deleteById(7L);
    }

    @Test
    void editSetRejectsMcqOutsideSet() {
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(set(1L, user(), null)));
        when(mcqRepository.existsByIdAndSetId(9L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> service.editSet(
                new EditSetRequest(uuid(1).toString(), null, "MCQ", null, List.of(9L)), "u@x"))
                .isInstanceOf(SecurityException.class).hasMessage("MCQ does not belong to this set");
    }

    @Test
    void editSetDeletesOwnedFlashcard() {
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(set(1L, user(), null)));
        when(flashcardRepository.existsByIdAndSetId(8L, 1L)).thenReturn(true);

        service.editSet(new EditSetRequest(uuid(1).toString(), null, "FLASHCARD", null, List.of(8L)), "u@x");

        verify(flashcardRepository).deleteById(8L);
    }

    @Test
    void editSetRejectsFlashcardOutsideSet() {
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(set(1L, user(), null)));
        when(flashcardRepository.existsByIdAndSetId(10L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> service.editSet(
                new EditSetRequest(uuid(1).toString(), null, "FLASHCARD", null, List.of(10L)), "u@x"))
                .isInstanceOf(SecurityException.class).hasMessage("Flashcard does not belong to this set");
    }

    @Test
    void editSetRejectsInvalidContentType() {
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(set(1L, user(), null)));

        assertThatThrownBy(() -> service.editSet(
                new EditSetRequest(uuid(1).toString(), null, "bad", null, List.of()), "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Invalid set content type");
    }

    @Test
    void editSetRejectsMissingSet() {
        when(setRepository.findByPublicId(uuid(2))).thenThrow(new IllegalArgumentException("Set not found"));

        assertThatThrownBy(() -> service.editSet(new EditSetRequest(uuid(2).toString(), null, null, null, null), "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
    }

    @Test
    void editSetRejectsNonOwner() {
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(set(1L, user(), null)));

        assertThatThrownBy(() -> service.editSet(new EditSetRequest(uuid(1).toString(), null, null, null, null), "other"))
                .isInstanceOf(SecurityException.class).hasMessage("Forbidden");
    }

    @Test
    void copySetCopiesMcqsAndInitializesSrs() {
        User user = user();
        Set source = set(1L, user, null);
        Mcq mcq = new Mcq();
        mcq.setQuestion("Q");
        mcq.setOption1("A");
        mcq.setAnswer(1);
        source.setMcqs(List.of(mcq));
        stubCopySet(user, source);

        service.copySet(uuid(1).toString(), 2L, "u@x");

        verify(mcqRepository).save(argThat(copy -> copy.getQuestion().equals("Q")
                && copy.getSet().getId() == 3L));
        verify(studyProgressApi).initialize(eq(StudyKind.MCQ), anyList());
        verify(studyProgressApi, never()).initialize(eq(StudyKind.FLASHCARD), anyList());
    }

    @Test
    void copySetCopiesFlashcardsAndInitializesSrs() {
        User user = user();
        Set source = set(1L, user, null);
        Flashcard card = new Flashcard();
        card.setFront("F");
        card.setBack("B");
        source.setFlashcards(List.of(card));
        stubCopySet(user, source);

        service.copySet(uuid(1).toString(), 2L, "u@x");

        verify(flashcardRepository).save(argThat(copy -> copy.getFront().equals("F")
                && copy.getBack().equals("B") && copy.getSet().getId() == 3L));
        verify(studyProgressApi).initialize(eq(StudyKind.FLASHCARD), anyList());
        verify(studyProgressApi, never()).initialize(eq(StudyKind.MCQ), anyList());
    }

    @Test
    void copySetReturnsSavedCopyId() {
        User user = user();
        Set source = set(1L, user, null);
        stubCopySet(user, source);

        assertThat(service.copySet(uuid(1).toString(), 2L, "u@x")).isNotBlank();
    }

    @Test
    void copySetRejectsMissingSourceSet() {
        when(setRepository.findByPublicId(uuid(9))).thenThrow(new IllegalArgumentException("Set not found"));

        assertThatThrownBy(() -> service.copySet(uuid(9).toString(), 2L, "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
    }

    @Test
    void copySetRejectsMissingUser() {
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(set(1L, user(), null)));
        when(identityUserLookup.requireIdByEmail("missing")).thenThrow(new IllegalArgumentException("User not found"));

        assertThatThrownBy(() -> service.copySet(uuid(1).toString(), 2L, "missing"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
    }

    @Test
    void copySetRejectsPrivateSourceOwnedByAnotherUser() {
        Set privateSet = set(1L, userWithId(1L), null);
        privateSet.setPublic(false);
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(privateSet));
        when(identityUserLookup.requireIdByEmail("other@x")).thenReturn(2L);

        assertThatThrownBy(() -> service.copySet(uuid(1).toString(), 2L, "other@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
        verify(setRepository, never()).save(any(Set.class));
    }

    @Test
    void copySetAllowsPublicSourceOwnedByAnotherUser() {
        User owner = userWithId(1L);
        Set publicSet = set(1L, owner, null);
        publicSet.setPublic(true);
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(publicSet));
        when(identityUserLookup.requireIdByEmail("other@x")).thenReturn(2L);
        when(folderRepository.findByIdAndUserId(2L, 2L)).thenReturn(Optional.of(folder(2L, userWithId(2L))));
        when(setRepository.save(any(Set.class))).thenAnswer(invocation -> {
            Set copy = invocation.getArgument(0);
            ReflectionTestUtils.setField(copy, "id", 3L);
            return copy;
        });

        assertThat(service.copySet(uuid(1).toString(), 2L, "other@x")).isNotBlank();
    }

    private void stubCopySet(User user, Set source) {
        when(setRepository.findByPublicId(uuid(1))).thenReturn(Optional.of(source));
        when(identityUserLookup.requireIdByEmail("u@x")).thenReturn(user.getId());
        when(folderRepository.findByIdAndUserId(2L, user.getId())).thenReturn(Optional.of(folder(2L, user)));
        when(setRepository.save(any(Set.class))).thenAnswer(invocation -> {
            Set copy = invocation.getArgument(0);
            ReflectionTestUtils.setField(copy, "id", 3L);
            return copy;
        });
    }

    private void stubSetSummary(long setId, List<Set> sets, long mcqCount, long flashcardCount,
                                List<SetStatsDto> mcqStats, List<SetStatsDto> flashcardStats) {
        when(mcqRepository.countMcqsGroupedBySetIds(anyList()))
                .thenReturn(List.<Object[]>of(new Object[]{setId, mcqCount}));
        when(flashcardRepository.countFlashcardsGroupedBySetIds(anyList()))
                .thenReturn(List.<Object[]>of(new Object[]{setId, flashcardCount}));
        List<Mcq> mcqs = new ArrayList<>();
        Map<Long, StudyItemProgress> mcqProgress = new HashMap<>();
        long id = setId * 100;
        for (SetStatsDto stats : mcqStats) {
            for (long n = 0; n < stats.newC(); n++) addMcq(setId, sets, mcqs, mcqProgress, id++, "newC");
            for (long n = 0; n < stats.learn(); n++) addMcq(setId, sets, mcqs, mcqProgress, id++, "learn");
            for (long n = 0; n < stats.due(); n++) addMcq(setId, sets, mcqs, mcqProgress, id++, "due");
        }
        List<Flashcard> cards = new ArrayList<>();
        Map<Long, StudyItemProgress> cardProgress = new HashMap<>();
        id = setId * 1000;
        for (SetStatsDto stats : flashcardStats) {
            for (long n = 0; n < stats.newC(); n++) addFlashcard(setId, sets, cards, cardProgress, id++, "newC");
            for (long n = 0; n < stats.learn(); n++) addFlashcard(setId, sets, cards, cardProgress, id++, "learn");
            for (long n = 0; n < stats.due(); n++) addFlashcard(setId, sets, cards, cardProgress, id++, "due");
        }
        when(mcqRepository.findAllBySetIdIn(anyList())).thenReturn(mcqs);
        when(flashcardRepository.findAllBySetIdIn(anyList())).thenReturn(cards);
        when(studyProgressApi.progress(eq(StudyKind.MCQ), anyList())).thenReturn(mcqProgress);
        when(studyProgressApi.progress(eq(StudyKind.FLASHCARD), anyList())).thenReturn(cardProgress);
    }

    private void addMcq(long setId, List<Set> sets, List<Mcq> items, Map<Long, StudyItemProgress> progress, long id, String state) {
        Mcq item = new Mcq();
        ReflectionTestUtils.setField(item, "id", id);
        item.setSet(sets.stream().filter(set -> set.getId() == setId).findFirst().orElseGet(() -> set(setId, user(), null)));
        items.add(item);
        progress.put(id, new StudyItemProgress(0, 2.5f, 0, state));
    }

    private void addFlashcard(long setId, List<Set> sets, List<Flashcard> items, Map<Long, StudyItemProgress> progress, long id, String state) {
        Flashcard item = new Flashcard();
        ReflectionTestUtils.setField(item, "id", id);
        item.setSet(sets.stream().filter(set -> set.getId() == setId).findFirst().orElseGet(() -> set(setId, user(), null)));
        items.add(item);
        progress.put(id, new StudyItemProgress(0, 2.5f, 0, state));
    }

    private static UUID uuid(long n) {
        return new UUID(0, n);
    }

    private static User user() {
        User user = new User();
        user.setEmail("u@x");
        ReflectionTestUtils.setField(user, "id", 1L);
        return user;
    }

    private static User userWithId(long id) {
        User user = user();
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }

    private static Folder folder(long id, User owner) {
        Folder folder = new Folder();
        ReflectionTestUtils.setField(folder, "id", id);
        folder.setUserId(owner.getId());
        folder.setTitle("Folder");
        folder.setPublicId(UUID.randomUUID());
        return folder;
    }

    private static Set set(long id, User owner, Folder folder) {
        Set set = new Set();
        ReflectionTestUtils.setField(set, "id", id);
        set.setUserId(owner.getId());
        set.setFolder(folder);
        set.setTitle("Set");
        set.setPublic(true);
        return set;
    }
}
