package com.andy.recallify.features.set.service;

import com.andy.recallify.features.set.dto.EditSetRequest;
import com.andy.recallify.features.set.dto.SetStatsDto;
import com.andy.recallify.features.set.model.Flashcard;
import com.andy.recallify.features.set.model.FlashcardSRS;
import com.andy.recallify.features.set.model.Folder;
import com.andy.recallify.features.set.model.Mcq;
import com.andy.recallify.features.set.model.McqSRS;
import com.andy.recallify.features.set.model.Set;
import com.andy.recallify.features.set.repository.FlashcardRepository;
import com.andy.recallify.features.set.repository.FlashcardSRSRepository;
import com.andy.recallify.features.set.repository.FolderRepository;
import com.andy.recallify.features.set.repository.McqRepository;
import com.andy.recallify.features.set.repository.McqSRSRepository;
import com.andy.recallify.features.set.repository.SetRepository;
import com.andy.recallify.features.user.model.User;
import com.andy.recallify.features.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SetServiceTest {
    @Mock private SetRepository setRepository;
    @Mock private FolderRepository folderRepository;
    @Mock private UserRepository userRepository;
    @Mock private McqRepository mcqRepository;
    @Mock private FlashcardRepository flashcardRepository;
    @Mock private FlashcardSRSRepository flashcardSRSRepository;
    @Mock private McqSRSRepository mcqSRSRepository;
    @InjectMocks private SetService service;

    @Test
    void createSetTrimsTitleAndSavesWithOwnedFolder() {
        User user = user();
        Folder folder = folder(4L, user);
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(user));
        when(folderRepository.findByIdAndUser(4L, user)).thenReturn(Optional.of(folder));
        when(setRepository.save(any(Set.class))).thenAnswer(invocation -> {
            Set saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 8L);
            return saved;
        });

        assertThat(service.createSet("  Biology ", true, 4L, "u@x")).isEqualTo(8L);
        verify(setRepository).save(argThat(set -> set.getTitle().equals("Biology")
                && set.isPublic() && set.getFolder() == folder));
    }

    @Test
    void createSetRejectsMissingUser() {
        when(userRepository.findByEmail("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createSet("Title", false, 1L, "missing"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
    }

    @Test
    void createSetRejectsBlankTitle() {
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(user()));

        assertThatThrownBy(() -> service.createSet("  ", false, 1L, "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set title is required.");
    }

    @Test
    void createSetRejectsDuplicateTitle() {
        User user = user();
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(user));
        when(setRepository.existsByTitleAndUser("Taken", user)).thenReturn(true);

        assertThatThrownBy(() -> service.createSet("Taken", false, 1L, "u@x"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("You already have a set with this title.");
    }

    @Test
    void createSetRequiresFolderId() {
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(user()));

        assertThatThrownBy(() -> service.createSet("Title", false, null, "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Folder id is required.");
    }

    @Test
    void createSetRejectsFolderNotOwnedByUser() {
        User user = user();
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(user));
        when(folderRepository.findByIdAndUser(9L, user)).thenReturn(Optional.empty());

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
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(owner));
        when(setRepository.findAllByUser(owner)).thenReturn(List.of(owned));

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
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(owner));
        when(setRepository.findAllByUser(owner)).thenReturn(List.of());

        assertThat(service.getMySets("u@x")).isEmpty();
    }

    @Test
    void getMySetsRejectsMissingUser() {
        when(userRepository.findByEmail("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getMySets("missing"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
    }

    @Test
    void getPublicSetsMarksViewerAsOwner() {
        User owner = userWithId(1L);
        Set shared = set(2L, owner, folder(3L, owner));
        stubSetSummary(2L, List.of(shared), 2L, 1L, List.of(), List.of());
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(owner));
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
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(viewer));
        when(setRepository.findAllByIsPublicTrue()).thenReturn(List.of(shared));

        assertThat(service.getPublicSets("u@x")).singleElement().satisfies(dto -> {
            assertThat(dto.isOwner()).isFalse();
            assertThat(dto.type()).isEqualTo("FLASHCARD");
            assertThat(dto.folderId()).isNull();
        });
    }

    @Test
    void getPublicSetsRejectsMissingUser() {
        when(userRepository.findByEmail("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getPublicSets("missing"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
    }

    @Test
    void getSetByIdMapsContentCountsAndMissingStatsToZero() {
        Set set = set(5L, user(), folder(1L, user()));
        when(setRepository.findById(5L)).thenReturn(Optional.of(set));
        when(mcqRepository.countMcqsBySetId(5L)).thenReturn(1);
        when(flashcardRepository.countFlashcardsBySetId(5L)).thenReturn(2);
        when(mcqSRSRepository.countMcqStats(5L)).thenReturn(new SetStatsDto(5L, 1L, 2L, 3L));
        when(flashcardSRSRepository.countFlashcardStats(5L)).thenReturn(null);

        assertThat(service.getSetById(5L, "u@x")).satisfies(dto -> {
            assertThat(dto.count()).isEqualTo(2);
            assertThat(dto.type()).isEqualTo("FLASHCARD");
            assertThat(dto.newC()).isZero();
            assertThat(dto.learn()).isZero();
            assertThat(dto.due()).isZero();
        });
    }

    @Test
    void getSetByIdRejectsMissingSet() {
        when(setRepository.findById(6L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getSetById(6L, "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
    }

    @Test
    void getSetByIdAllowsOwnerToReadPrivateSetAndFolderMetadata() {
        User owner = user();
        Folder folder = folder(1L, owner);
        Set set = set(5L, owner, folder);
        set.setPublic(false);
        when(setRepository.findById(5L)).thenReturn(Optional.of(set));

        assertThat(service.getSetById(5L, "u@x")).satisfies(dto -> {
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

        assertThatThrownBy(() -> service.getSetById(5L, "other@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
        verifyNoSetMetadataLookups();
    }

    @Test
    void getSetByIdAllowsPublicSetButHidesPrivateParentFolderFromOtherUsers() {
        User owner = user();
        Set set = set(5L, owner, folder(1L, owner));
        when(setRepository.findById(5L)).thenReturn(Optional.of(set));

        assertThat(service.getSetById(5L, "other@x")).satisfies(dto -> {
            assertThat(dto.isOwner()).isFalse();
            assertThat(dto.folderId()).isNull();
            assertThat(dto.folderTitle()).isNull();
            assertThat(dto.folderPublicId()).isNull();
        });
    }

    private void verifyNoSetMetadataLookups() {
        verify(mcqRepository, never()).countMcqsBySetId(any());
        verify(flashcardRepository, never()).countFlashcardsBySetId(any());
        verify(mcqSRSRepository, never()).countMcqStats(any());
        verify(flashcardSRSRepository, never()).countFlashcardStats(any());
    }

    @Test
    void deleteSetDeletesOwnedSet() {
        Set set = set(1L, user(), null);
        when(setRepository.findById(1L)).thenReturn(Optional.of(set));

        service.deleteSetById(1L, "u@x");

        verify(setRepository).delete(set);
    }

    @Test
    void deleteSetRejectsNonOwner() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(1L, user(), null)));

        assertThatThrownBy(() -> service.deleteSetById(1L, "other"))
                .isInstanceOf(SecurityException.class).hasMessage("Forbidden");
    }

    @Test
    void deleteSetRejectsMissingSet() {
        when(setRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.deleteSetById(2L, "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
    }

    @Test
    void deleteSetRejectsNullEmail() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(1L, user(), null)));

        assertThatThrownBy(() -> service.deleteSetById(1L, null))
                .isInstanceOf(SecurityException.class).hasMessage("Forbidden");
    }

    @Test
    void editSetTrimsTitleAndUpdatesVisibility() {
        Set set = set(1L, user(), null);
        when(setRepository.findById(1L)).thenReturn(Optional.of(set));

        service.editSet(new EditSetRequest(1L, " New ", null, true, null), "u@x");

        assertThat(set.getTitle()).isEqualTo("New");
        assertThat(set.isPublic()).isTrue();
    }

    @Test
    void editSetSkipsBlankTitleAndUnspecifiedVisibility() {
        Set set = set(1L, user(), null);
        when(setRepository.findById(1L)).thenReturn(Optional.of(set));

        service.editSet(new EditSetRequest(1L, "  ", null, null, null), "u@x");

        assertThat(set.getTitle()).isEqualTo("Set");
        assertThat(set.isPublic()).isTrue();
    }

    @Test
    void editSetDeletesOwnedMcq() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(1L, user(), null)));
        when(mcqRepository.existsByIdAndSetId(7L, 1L)).thenReturn(true);

        service.editSet(new EditSetRequest(1L, null, "MCQ", null, List.of(7L)), "u@x");

        verify(mcqRepository).deleteById(7L);
    }

    @Test
    void editSetRejectsMcqOutsideSet() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(1L, user(), null)));
        when(mcqRepository.existsByIdAndSetId(9L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> service.editSet(
                new EditSetRequest(1L, null, "MCQ", null, List.of(9L)), "u@x"))
                .isInstanceOf(SecurityException.class).hasMessage("MCQ does not belong to this set");
    }

    @Test
    void editSetDeletesOwnedFlashcard() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(1L, user(), null)));
        when(flashcardRepository.existsByIdAndSetId(8L, 1L)).thenReturn(true);

        service.editSet(new EditSetRequest(1L, null, "FLASHCARD", null, List.of(8L)), "u@x");

        verify(flashcardRepository).deleteById(8L);
    }

    @Test
    void editSetRejectsFlashcardOutsideSet() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(1L, user(), null)));
        when(flashcardRepository.existsByIdAndSetId(10L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> service.editSet(
                new EditSetRequest(1L, null, "FLASHCARD", null, List.of(10L)), "u@x"))
                .isInstanceOf(SecurityException.class).hasMessage("Flashcard does not belong to this set");
    }

    @Test
    void editSetRejectsInvalidContentType() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(1L, user(), null)));

        assertThatThrownBy(() -> service.editSet(
                new EditSetRequest(1L, null, "bad", null, List.of()), "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Invalid set content type");
    }

    @Test
    void editSetRejectsMissingSet() {
        when(setRepository.findById(2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.editSet(new EditSetRequest(2L, null, null, null, null), "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
    }

    @Test
    void editSetRejectsNonOwner() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(1L, user(), null)));

        assertThatThrownBy(() -> service.editSet(new EditSetRequest(1L, null, null, null, null), "other"))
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

        service.copySet(1L, 2L, "u@x");

        verify(mcqRepository).save(argThat(copy -> copy.getQuestion().equals("Q")
                && copy.getSet().getId() == 3L));
        verify(mcqSRSRepository).save(any(McqSRS.class));
        verify(flashcardSRSRepository, never()).save(any(FlashcardSRS.class));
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

        service.copySet(1L, 2L, "u@x");

        verify(flashcardRepository).save(argThat(copy -> copy.getFront().equals("F")
                && copy.getBack().equals("B") && copy.getSet().getId() == 3L));
        verify(flashcardSRSRepository).save(any(FlashcardSRS.class));
        verify(mcqSRSRepository, never()).save(any(McqSRS.class));
    }

    @Test
    void copySetReturnsSavedCopyId() {
        User user = user();
        Set source = set(1L, user, null);
        stubCopySet(user, source);

        assertThat(service.copySet(1L, 2L, "u@x")).isEqualTo(3L);
    }

    @Test
    void copySetRejectsMissingSourceSet() {
        when(setRepository.findById(9L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.copySet(9L, 2L, "u@x"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
    }

    @Test
    void copySetRejectsMissingUser() {
        when(setRepository.findById(1L)).thenReturn(Optional.of(set(1L, user(), null)));
        when(userRepository.findByEmail("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.copySet(1L, 2L, "missing"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
    }

    private void stubCopySet(User user, Set source) {
        when(setRepository.findById(1L)).thenReturn(Optional.of(source));
        when(userRepository.findByEmail("u@x")).thenReturn(Optional.of(user));
        when(folderRepository.findByIdAndUser(2L, user)).thenReturn(Optional.of(folder(2L, user)));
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
        when(mcqSRSRepository.countMcqStatsGrouped(anyList())).thenReturn(mcqStats);
        when(flashcardSRSRepository.countFlashcardStatsGrouped(anyList())).thenReturn(flashcardStats);
    }

    private static User user() {
        User user = new User();
        user.setEmail("u@x");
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
        folder.setUser(owner);
        folder.setTitle("Folder");
        folder.setPublicId(UUID.randomUUID());
        return folder;
    }

    private static Set set(long id, User owner, Folder folder) {
        Set set = new Set();
        ReflectionTestUtils.setField(set, "id", id);
        set.setUser(owner);
        set.setFolder(folder);
        set.setTitle("Set");
        set.setPublic(true);
        return set;
    }
}
