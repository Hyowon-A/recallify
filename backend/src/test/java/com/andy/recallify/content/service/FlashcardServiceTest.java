package com.andy.recallify.content.service;

import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.content.dto.FlashcardDto;
import com.andy.recallify.content.model.Flashcard;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.FlashcardRepository;
import com.andy.recallify.content.repository.SetRepository;
import com.andy.recallify.generation.api.GenerationApi;
import com.andy.recallify.study.api.StudyProgressApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FlashcardServiceTest {
    @Mock private FlashcardRepository flashcardRepository;
    @Mock private SetRepository setRepository;
    @Mock private GenerationApi generationApi;
    @Mock private FlashcardParser flashcardParser;
    @Mock private StudyProgressApi studyProgressApi;
    @Mock private ContentSetLookupApi contentSetLookup;
    @InjectMocks private FlashcardService service;

    @Test
    void generationChecksOwnershipBeforeCallingGenerationApi() throws Exception {
        var file = new MockMultipartFile("file", "notes.pdf", "application/pdf", new byte[]{1});
        doThrow(new SecurityException("Forbidden")).when(contentSetLookup).requireOwner(3L, "viewer@example.com");

        assertThatThrownBy(() -> service.generateAndSaveFlashcardsFromPdf(3L, file, 2L, "easy", "viewer@example.com"))
                .isInstanceOf(SecurityException.class);

        verifyNoInteractions(generationApi, flashcardParser, flashcardRepository, studyProgressApi);
    }

    @Test
    void readsRequireOwnerOrPublicAccess() {
        when(flashcardRepository.findBySetId(3L)).thenReturn(List.of());
        when(studyProgressApi.progress(any(), anyList())).thenReturn(Map.of());

        List<FlashcardDto> result = service.getFlashcards(3L, "viewer@example.com");

        assertThat(result).isEmpty();
        verify(contentSetLookup).requireOwnerOrPublic(3L, "viewer@example.com");
    }

    @Test
    void reviewChecksOwnershipOfTheFlashcardsSetBeforeUpdatingProgress() {
        Set set = new Set();
        ReflectionTestUtils.setField(set, "id", 3L);
        Flashcard card = new Flashcard();
        card.setSet(set);
        when(flashcardRepository.findById(11L)).thenReturn(Optional.of(card));
        doThrow(new SecurityException("Forbidden")).when(contentSetLookup).requireOwner(3L, "viewer@example.com");

        assertThatThrownBy(() -> service.updateFlashcardSRS(11L, 3, "viewer@example.com"))
                .isInstanceOf(SecurityException.class);

        verifyNoInteractions(studyProgressApi);
    }
}
