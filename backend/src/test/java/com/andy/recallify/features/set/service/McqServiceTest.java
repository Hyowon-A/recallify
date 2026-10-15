package com.andy.recallify.features.set.service;

import com.andy.recallify.features.generation.service.GeminiService;
import com.andy.recallify.features.generation.service.PdfUploadService;
import com.andy.recallify.features.set.dto.McqDto;
import com.andy.recallify.features.set.dto.McqParser;
import com.andy.recallify.features.set.model.Mcq;
import com.andy.recallify.features.set.model.McqSRS;
import com.andy.recallify.features.set.model.Set;
import com.andy.recallify.features.set.repository.McqRepository;
import com.andy.recallify.features.set.repository.McqSRSRepository;
import com.andy.recallify.features.set.repository.SetRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class McqServiceTest {
    @Mock private McqRepository mcqRepository;
    @Mock private SetRepository setRepository;
    @Mock private GeminiService geminiService;
    @Mock private PdfUploadService pdfUploadService;
    @Mock private McqParser mcqParser;
    @Mock private McqSRSRepository mcqSRSRepository;
    @InjectMocks private McqService mcqService;

    @Test
    void generateAndSaveMcqsExtractsParsesAndInitializesSrs() throws Exception {
        Set set = new Set();
        Mcq mcq = new Mcq();
        List<Mcq> mcqs = List.of(mcq);
        MockMultipartFile file = new MockMultipartFile("file", "notes.pdf", "application/pdf", new byte[]{1});
        when(setRepository.findById(3L)).thenReturn(Optional.of(set));
        when(pdfUploadService.extractTextFromPdf(file)).thenReturn("source text");
        when(geminiService.generateMcqs("source text", 2L, "easy")).thenReturn("json");
        when(mcqParser.parse("json", set)).thenReturn(mcqs);

        mcqService.generateAndSaveMcqsFromPdf(3L, file, 2L, "easy");

        verify(mcqRepository).saveAll(mcqs);
        ArgumentCaptor<List> captor = ArgumentCaptor.forClass(List.class);
        verify(mcqSRSRepository).saveAll(captor.capture());
        McqSRS srs = (McqSRS) captor.getValue().get(0);
        assertThat(srs.getMcq()).isSameAs(mcq);
        assertThat(srs.getInterval_hours()).isEqualTo(0);
        assertThat(srs.getRepetitions()).isZero();
        assertThat(srs.getEf()).isEqualTo(2.5f);
    }

    @Test
    void generateAndSaveMcqsRejectsMissingSet() {
        when(setRepository.findById(3L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> mcqService.generateAndSaveMcqsFromPdf(3L, null, 2L, "easy"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Set not found");
        verifyNoInteractions(pdfUploadService, geminiService, mcqParser, mcqRepository, mcqSRSRepository);
    }

    @Test
    void getMcqsMapsAnswerOptionsAndSrsStates() {
        List<Mcq> mcqs = List.of(mcq(11L, 1), mcq(12L, 2), mcq(13L, 3), mcq(14L, 4));
        when(mcqRepository.findBySetId(3L)).thenReturn(mcqs);
        when(mcqSRSRepository.findByMcqId(11L)).thenReturn(Optional.of(srs(null, 0, null)));
        when(mcqSRSRepository.findByMcqId(12L)).thenReturn(Optional.of(srs(Timestamp.valueOf(LocalDateTime.now().minusDays(1)), 1, null)));
        when(mcqSRSRepository.findByMcqId(13L)).thenReturn(Optional.of(srs(Timestamp.valueOf(LocalDateTime.now().minusDays(1)), 3, Timestamp.valueOf(LocalDateTime.now().minusMinutes(1)))));
        when(mcqSRSRepository.findByMcqId(14L)).thenReturn(Optional.of(srs(Timestamp.valueOf(LocalDateTime.now()), 3, Timestamp.valueOf(LocalDateTime.now().plusDays(1)))));

        List<McqDto> result = mcqService.getMcqs(3L);

        assertThat(result).extracting(McqDto::srsType).containsExactly("newC", "learn", "due", "");
        for (int i = 0; i < result.size(); i++) {
            assertThat(result.get(i).options()).hasSize(4);
            assertThat(result.get(i).options()).filteredOn(option -> option.correct()).singleElement()
                    .extracting(option -> option.id()).isEqualTo(String.valueOf((char) ('A' + i)));
        }
    }

    @Test
    void getMcqsRejectsMissingSrs() {
        when(mcqRepository.findBySetId(3L)).thenReturn(List.of(mcq(11L, 1)));
        when(mcqSRSRepository.findByMcqId(11L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> mcqService.getMcqs(3L))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("MCQ not found");
    }

    @Test
    void updateMcqSrsRejectsMissingRecord() {
        when(mcqSRSRepository.findByMcqId(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> mcqService.updateMcqSRS(7L, 3, 24, 2.5f, 0))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("MCQ not found");
    }

    @Test
    void updateMcqSrsSchedulesGradesAndCapsLongIntervals() {
        McqSRS srs = new McqSRS();
        when(mcqSRSRepository.findByMcqId(7L)).thenReturn(Optional.of(srs));

        mcqService.updateMcqSRS(7L, 1, 30, 1.4f, 0);
        assertThat(srs.getInterval_hours()).isEqualTo(1);
        assertThat(srs.getRepetitions()).isZero();
        assertThat(srs.getEf()).isEqualTo(1.3f);

        mcqService.updateMcqSRS(7L, 1, 30, 2.5f, 1);
        assertThat(srs.getInterval_hours()).isEqualTo(24);

        mcqService.updateMcqSRS(7L, 2, 30, 2.5f, 0);
        assertThat(srs.getInterval_hours()).isEqualTo(12);
        mcqService.updateMcqSRS(7L, 3, 30, 2.5f, 0);
        assertThat(srs.getInterval_hours()).isEqualTo(24);
        mcqService.updateMcqSRS(7L, 4, 30, 2.5f, 0);
        assertThat(srs.getInterval_hours()).isEqualTo(48);

        mcqService.updateMcqSRS(7L, 2, 30, 2.5f, 1);
        assertThat(srs.getInterval_hours()).isEqualTo(72);
        mcqService.updateMcqSRS(7L, 3, 30, 2.5f, 1);
        assertThat(srs.getInterval_hours()).isEqualTo(144);
        mcqService.updateMcqSRS(7L, 5, 30, 2.5f, 1);
        assertThat(srs.getInterval_hours()).isEqualTo(288);

        mcqService.updateMcqSRS(7L, 2, 2000, 2.5f, 3);
        assertThat(srs.getInterval_hours()).isEqualTo(1440);
        assertThat(srs.getRepetitions()).isEqualTo(4);
        assertThat(srs.getLastReviewedAt()).isNotNull();
        assertThat(srs.getNextReviewAt()).isNotNull();
        verify(mcqSRSRepository, times(9)).save(srs);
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

    private static McqSRS srs(Timestamp reviewed, int repetitions, Timestamp next) {
        McqSRS srs = new McqSRS();
        srs.setInterval_hours(10);
        srs.setEf(2.5f);
        srs.setRepetitions(repetitions);
        srs.setLastReviewedAt(reviewed);
        srs.setNextReviewAt(next);
        return srs;
    }
}
