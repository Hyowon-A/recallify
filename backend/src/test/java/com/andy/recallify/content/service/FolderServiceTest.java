package com.andy.recallify.content.service;

import com.andy.recallify.content.dto.FolderDto;
import com.andy.recallify.content.dto.SetDto;
import com.andy.recallify.content.model.Folder;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.FlashcardRepository;
import com.andy.recallify.content.repository.FolderRepository;
import com.andy.recallify.content.repository.McqRepository;
import com.andy.recallify.content.repository.SetRepository;
import com.andy.recallify.study.repository.McqSRSRepository;
import com.andy.recallify.study.repository.FlashcardSRSRepository;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.api.IdentityUserLookup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FolderServiceTest {
    @BeforeEach
    void defaultIdentityIdForOwnerFixture() {
        lenient().when(identityUserLookup.requireIdByEmail(org.mockito.ArgumentMatchers.anyString()))
                .thenAnswer(invocation -> {
                    String email = invocation.getArgument(0);
                    return email.equals("u@x") || email.equals("user@example.com") ? 1L : 2L;
                });
    }

    @Mock private FolderRepository folderRepository;
    @Mock private SetRepository setRepository;
    @Mock private IdentityUserLookup identityUserLookup;
    @Mock private McqRepository mcqRepository;
    @Mock private FlashcardRepository flashcardRepository;
    @Mock private SetService setService;
    @InjectMocks private FolderService folderService;

    @Test
    void getFolderHandlesMissingAndEmptyFolders() {
        when(identityUserLookup.requireIdByEmail("missing@example.com")).thenThrow(new IllegalArgumentException("User not found"));
        assertThatThrownBy(() -> folderService.getMyFolders("missing@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");

        User user = user();
        when(identityUserLookup.requireIdByEmail(user.getEmail())).thenReturn(user.getId());
        when(folderRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId())).thenReturn(List.of());
        assertThat(folderService.getMyFolders(user.getEmail())).isEmpty();
        verifyNoInteractions(setRepository, mcqRepository, flashcardRepository);
    }

    @Test
    void getFolderCountsSetTypesAndSkipsSetsOutsideOwnedFolders() {
        User user = user();
        Folder mcqFolder = folder(1L, true);
        Folder flashFolder = folder(2L, false);
        Set mcqSet = set(10L, user, mcqFolder);
        Set flashSet = set(11L, user, flashFolder);
        Set outsideSet = set(12L, user, folder(3L, false));
        when(identityUserLookup.requireIdByEmail(user.getEmail())).thenReturn(user.getId());
        when(folderRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId())).thenReturn(List.of(mcqFolder, flashFolder));
        when(setRepository.findAllByUserId(user.getId())).thenReturn(List.of(mcqSet, flashSet, outsideSet));
        when(mcqRepository.countMcqsGroupedBySetIds(List.of(10L, 11L))).thenReturn(Arrays.asList(
                null, new Object[]{10L}, new Object[]{null, 2L}, new Object[]{10L, null}, new Object[]{10L, 2L}));
        when(flashcardRepository.countFlashcardsGroupedBySetIds(List.of(10L, 11L))).thenReturn(List.of(
                new Object[]{10L, 1L}, new Object[]{11L, 3L}));

        List<FolderDto> result = folderService.getMyFolders(user.getEmail());

        assertThat(result).extracting(FolderDto::mcqSetCount).containsExactly(1, 0);
        assertThat(result).extracting(FolderDto::flashSetCount).containsExactly(0, 1);
        assertThat(result.get(0).publicId()).isNotNull();
    }

    @Test
    void getFolderHandlesFoldersWithoutSetsAndNullPublicIds() {
        User user = user();
        Folder folder = new Folder();
        folder.setTitle("Empty");
        when(identityUserLookup.requireIdByEmail(user.getEmail())).thenReturn(user.getId());
        when(folderRepository.findAllByUserIdOrderByCreatedAtDesc(user.getId())).thenReturn(List.of(folder));
        when(setRepository.findAllByUserId(user.getId())).thenReturn(List.of());

        List<FolderDto> result = folderService.getMyFolders(user.getEmail());

        assertThat(result).singleElement().satisfies(dto -> {
            assertThat(dto.publicId()).isNull();
            assertThat(dto.mcqSetCount()).isZero();
            assertThat(dto.flashSetCount()).isZero();
        });
        verifyNoInteractions(mcqRepository, flashcardRepository);
    }

    @Test
    void createFolderNormalizesTitleAndDefaultsVisibilityToPrivate() {
        User user = user();
        when(identityUserLookup.requireIdByEmail(user.getEmail())).thenReturn(user.getId());
        when(folderRepository.save(any(Folder.class))).thenAnswer(invocation -> {
            Folder saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 12L);
            return saved;
        });

        Long id = folderService.createFolder("  Study  ", null, user.getEmail());

        assertThat(id).isEqualTo(12L);
        ArgumentCaptor<Folder> captor = ArgumentCaptor.forClass(Folder.class);
        verify(folderRepository).save(captor.capture());
        assertThat(captor.getValue().getTitle()).isEqualTo("Study");
        assertThat(captor.getValue().isPublic()).isFalse();
        assertThat(captor.getValue().getUserId()).isEqualTo(user.getId());
    }

    @Test
    void createFolderCanBePublicAndRejectsInvalidOrDuplicateNames() {
        User user = user();
        when(identityUserLookup.requireIdByEmail(user.getEmail())).thenReturn(user.getId());
        when(folderRepository.existsByTitleAndUserId("Public", user.getId())).thenReturn(false);
        when(folderRepository.existsByTitleAndUserId("Taken", user.getId())).thenReturn(true);
        when(folderRepository.save(any(Folder.class))).thenAnswer(invocation -> invocation.getArgument(0));

        folderService.createFolder("Public", true, user.getEmail());
        ArgumentCaptor<Folder> captor = ArgumentCaptor.forClass(Folder.class);
        verify(folderRepository).save(captor.capture());
        assertThat(captor.getValue().isPublic()).isTrue();
        assertThatThrownBy(() -> folderService.createFolder("  ", false, user.getEmail()))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Folder title is required.");
        assertThatThrownBy(() -> folderService.createFolder("Taken", false, user.getEmail()))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("You already have a folder with this title.");
        verify(folderRepository, times(1)).save(any(Folder.class));
    }

    @Test
    void createFolderRejectsMissingUser() {
        when(identityUserLookup.requireIdByEmail("missing@example.com")).thenThrow(new IllegalArgumentException("User not found"));

        assertThatThrownBy(() -> folderService.createFolder("Study", false, "missing@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
    }

    @Test
    void editFolderUpdatesTitleAndVisibility() {
        User user = user();
        Folder folder = folder(1L, false);
        when(identityUserLookup.requireIdByEmail(user.getEmail())).thenReturn(user.getId());
        when(folderRepository.findByIdAndUserId(1L, user.getId())).thenReturn(Optional.of(folder));

        folderService.editFolder(1L, " New title ", true, user.getEmail());
        assertThat(folder.getTitle()).isEqualTo("New title");
        assertThat(folder.isPublic()).isTrue();

        folderService.editFolder(1L, "New title", false, user.getEmail());
        assertThat(folder.isPublic()).isFalse();
        folderService.editFolder(1L, null, null, user.getEmail());
        assertThat(folder.getTitle()).isEqualTo("New title");
        assertThat(folder.isPublic()).isFalse();
    }

    @Test
    void editFolderRejectsMissingIdsUsersFoldersEmptyTitlesAndDuplicates() {
        assertThatThrownBy(() -> folderService.editFolder(null, "x", null, "user@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Folder id is required.");
        when(identityUserLookup.requireIdByEmail("missing@example.com")).thenThrow(new IllegalArgumentException("User not found"));
        assertThatThrownBy(() -> folderService.editFolder(1L, "x", null, "missing@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");

        User user = user();
        Folder folder = folder(1L, false);
        when(identityUserLookup.requireIdByEmail(user.getEmail())).thenReturn(user.getId());
        when(folderRepository.findByIdAndUserId(1L, user.getId())).thenReturn(Optional.of(folder));
        when(folderRepository.findByIdAndUserId(2L, user.getId())).thenThrow(new IllegalArgumentException("Folder not found"));
        when(folderRepository.existsByTitleAndUserId("Taken", user.getId())).thenReturn(true);
        assertThatThrownBy(() -> folderService.editFolder(2L, null, null, user.getEmail()))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Folder not found");
        assertThatThrownBy(() -> folderService.editFolder(1L, "  ", null, user.getEmail()))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Folder title cannot be empty.");
        assertThatThrownBy(() -> folderService.editFolder(1L, "Taken", null, user.getEmail()))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("You already have a folder with this title.");
    }

    @Test
    void deleteFolderDeletesOwnedFolder() {
        User user = user();
        ReflectionTestUtils.setField(user, "id", 9L);
        when(identityUserLookup.requireIdByEmail(user.getEmail())).thenReturn(user.getId());
        when(folderRepository.deleteOwnedFolder(1L, 9L)).thenReturn(1);

        folderService.deleteFolder(1L, user.getEmail());

        verify(folderRepository).deleteOwnedFolder(1L, 9L);
    }

    @Test
    void deleteFolderRejectsMissingIdUserOrOwnedFolder() {
        assertThatThrownBy(() -> folderService.deleteFolder(null, "user@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Folder id is required.");
        when(identityUserLookup.requireIdByEmail("missing@example.com")).thenThrow(new IllegalArgumentException("User not found"));
        assertThatThrownBy(() -> folderService.deleteFolder(1L, "missing@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
        User user = user();
        when(identityUserLookup.requireIdByEmail(user.getEmail())).thenReturn(user.getId());
        when(folderRepository.deleteOwnedFolder(1L, user.getId())).thenReturn(0);
        assertThatThrownBy(() -> folderService.deleteFolder(1L, user.getEmail()))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Folder not found");
    }

    @Test
    void moveSetToFolderMovesOwnedSet() {
        User user = user();
        Set set = set(2L, user, null);
        Folder folder = folder(3L, false);
        when(setRepository.findById(2L)).thenReturn(Optional.of(set));
        when(identityUserLookup.requireIdByEmail(user.getEmail())).thenReturn(user.getId());
        when(folderRepository.findByIdAndUserId(3L, user.getId())).thenReturn(Optional.of(folder));

        folderService.moveSetToFolder(2L, 3L, user.getEmail());

        assertThat(set.getFolder()).isSameAs(folder);
    }

    @Test
    void moveSetToFolderRejectsMissingIdsRecordsAndNonOwner() {
        assertThatThrownBy(() -> folderService.moveSetToFolder(null, 1L, "user@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set id is required.");
        when(setRepository.findById(2L)).thenThrow(new IllegalArgumentException("Set not found"));
        assertThatThrownBy(() -> folderService.moveSetToFolder(2L, 1L, "user@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");

        Set owned = set(2L, user(), null);
        when(setRepository.findById(3L)).thenReturn(Optional.of(owned));
        doThrow(new SecurityException("Forbidden")).when(setService).assertSetOwner(owned, "other@example.com");
        assertThatThrownBy(() -> folderService.moveSetToFolder(3L, 1L, "other@example.com"))
                .isInstanceOf(SecurityException.class).hasMessage("Forbidden");

        when(setRepository.findById(4L)).thenReturn(Optional.of(set(4L, user(), null)));
        assertThatThrownBy(() -> folderService.moveSetToFolder(4L, null, "user@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Folder id is required.");
    }

    @Test
    void moveSetToFolderRejectsMissingUserOrFolder() {
        Set set = set(2L, user(), null);
        when(setRepository.findById(2L)).thenReturn(Optional.of(set));
        when(identityUserLookup.requireIdByEmail("missing@example.com")).thenThrow(new IllegalArgumentException("User not found"));
        assertThatThrownBy(() -> folderService.moveSetToFolder(2L, 3L, "missing@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");

        User user = user();
        when(identityUserLookup.requireIdByEmail(user.getEmail())).thenReturn(user.getId());
        when(folderRepository.findByIdAndUserId(3L, user.getId())).thenThrow(new IllegalArgumentException("Folder not found"));
        assertThatThrownBy(() -> folderService.moveSetToFolder(2L, 3L, user.getEmail()))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Folder not found");
    }

    @Test
    void getSetsInFolderDelegatesSummaryForOwnedFolder() {
        User user = user();
        Folder folder = folder(1L, false);
        Set set = set(2L, user, folder);
        List<Set> sets = List.of(set);
        List<SetDto> summaries = List.of(new SetDto(2L, "Set", false, 1, "MCQ", true, 1, 0, 0));
        when(identityUserLookup.requireIdByEmail(user.getEmail())).thenReturn(user.getId());
        when(folderRepository.findByIdAndUserId(1L, user.getId())).thenReturn(Optional.of(folder));
        when(setRepository.findAllByFolderIdAndUserId(1L, user.getId())).thenReturn(sets);
        when(setService.buildSetSummaries(eq(sets), any())).thenReturn(summaries);

        assertThat(folderService.getSetsInFolder(1L, user.getEmail())).isSameAs(summaries);
    }

    @Test
    void getSetsInFolderRejectsMissingIdUserOrFolder() {
        assertThatThrownBy(() -> folderService.getSetsInFolder(null, "user@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Folder id is required.");
        when(identityUserLookup.requireIdByEmail("missing@example.com")).thenThrow(new IllegalArgumentException("User not found"));
        assertThatThrownBy(() -> folderService.getSetsInFolder(1L, "missing@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
        User user = user();
        when(identityUserLookup.requireIdByEmail(user.getEmail())).thenReturn(user.getId());
        when(folderRepository.findByIdAndUserId(1L, user.getId())).thenThrow(new IllegalArgumentException("Folder not found"));
        assertThatThrownBy(() -> folderService.getSetsInFolder(1L, user.getEmail()))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Folder not found");
    }

    private static User user() {
        User user = new User();
        user.setEmail("user@example.com");
        ReflectionTestUtils.setField(user, "id", 1L);
        return user;
    }

    private static Folder folder(long id, boolean isPublic) {
        Folder folder = new Folder();
        ReflectionTestUtils.setField(folder, "id", id);
        folder.setPublicId(UUID.randomUUID());
        folder.setTitle("Folder " + id);
        folder.setPublic(isPublic);
        return folder;
    }

    private static Set set(long id, User user, Folder folder) {
        Set set = new Set();
        ReflectionTestUtils.setField(set, "id", id);
        set.setUserId(user.getId());
        set.setFolder(folder);
        set.setTitle("Set " + id);
        return set;
    }
}
