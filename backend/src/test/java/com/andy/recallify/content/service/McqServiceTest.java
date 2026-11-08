package com.andy.recallify.content.service;

import com.andy.recallify.content.dto.McqDto;
import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.content.model.Mcq;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.repository.McqRepository;
import com.andy.recallify.content.repository.SetRepository;
import com.andy.recallify.generation.api.GenerationApi;
import com.andy.recallify.study.api.StudyItemProgress;
import com.andy.recallify.study.api.StudyKind;
import com.andy.recallify.study.api.StudyProgressApi;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class McqServiceTest {
    @Mock private McqRepository mcqRepository;
    @Mock private SetRepository setRepository;
    @Mock private GenerationApi generationApi;
    @Mock private McqParser mcqParser;
    @Mock private StudyProgressApi studyProgressApi;
    @Mock private ContentSetLookupApi contentSetLookup;
    @InjectMocks private McqService service;

    @Test
    void generationUsesContextApisAndInitializesProgressByIds() throws Exception {
        Set set = new Set();
        Mcq mcq = mcq(11L, 1);
        var file = new MockMultipartFile("file", "notes.pdf", "application/pdf", new byte[]{1});
        when(setRepository.findById(3L)).thenReturn(Optional.of(set));
        when(generationApi.extractTextFromPdf(file)).thenReturn("source text");
        when(generationApi.generateMcqs("source text", 2L, "easy", "owner@example.com")).thenReturn("json");
        when(mcqParser.parse("json", set)).thenReturn(List.of(mcq));
        when(mcqRepository.saveAll(List.of(mcq))).thenReturn(List.of(mcq));

        service.generateAndSaveMcqsFromPdf(3L, file, 2L, "easy", "owner@example.com");

        verify(studyProgressApi).initialize(StudyKind.MCQ, List.of(11L));
    }

    @Test
    void generationRejectsMissingSetBeforeCallingOtherContexts() {
        when(setRepository.findById(3L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.generateAndSaveMcqsFromPdf(3L, null, 2L, "easy", "owner@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
        verifyNoInteractions(generationApi, studyProgressApi);
    }

    @Test
    void generationRejectsNonOwnerBeforeCallingGenerationApi() throws Exception {
        doThrow(new SecurityException("Forbidden")).when(contentSetLookup).requireOwner(3L, "viewer@example.com");

        assertThatThrownBy(() -> service.generateAndSaveMcqsFromPdf(3L, null, 2L, "easy", "viewer@example.com"))
                .isInstanceOf(SecurityException.class);
        verifyNoInteractions(generationApi, studyProgressApi);
    }

    @Test
    void getMcqsMapsContentAndStudyApiResults() {
        Mcq mcq = mcq(11L, 1);
        when(mcqRepository.findBySetId(3L)).thenReturn(List.of(mcq));
        when(studyProgressApi.progress(StudyKind.MCQ, List.of(11L)))
                .thenReturn(Map.of(11L, new StudyItemProgress(10, 2.5f, 0, "newC")));

        List<McqDto> result = service.getMcqs(3L, "viewer@example.com");
        verify(contentSetLookup).requireOwnerOrPublic(3L, "viewer@example.com");

        assertThat(result).singleElement().satisfies(dto -> {
            assertThat(dto.srsType()).isEqualTo("newC");
            assertThat(dto.options()).hasSize(4);
            assertThat(dto.options()).filteredOn(option -> option.correct()).singleElement()
                    .extracting(option -> option.id()).isEqualTo("A");
        });
    }

    @Test
    void reviewChecksOwnershipOfTheMcqsSetBeforeUpdatingProgress() {
        Set set = new Set();
        ReflectionTestUtils.setField(set, "id", 3L);
        Mcq mcq = mcq(11L, 1);
        mcq.setSet(set);
        when(mcqRepository.findById(11L)).thenReturn(Optional.of(mcq));
        doThrow(new SecurityException("Forbidden")).when(contentSetLookup).requireOwner(3L, "viewer@example.com");

        assertThatThrownBy(() -> service.updateMcqSRS(11L, 3, "viewer@example.com"))
                .isInstanceOf(SecurityException.class);
        verifyNoInteractions(studyProgressApi);
    }

    private static Mcq mcq(long id, int answer) {
        Mcq mcq = new Mcq();
        ReflectionTestUtils.setField(mcq, "id", id);
        mcq.setQuestion("Question");
        mcq.setOption1("A");
        mcq.setOption2("B");
        mcq.setOption3("C");
        mcq.setOption4("D");
        mcq.setAnswer(answer);
        return mcq;
    }
}
