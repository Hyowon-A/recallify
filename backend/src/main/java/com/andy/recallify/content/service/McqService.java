package com.andy.recallify.content.service;

import com.andy.recallify.shared.error.NotFoundException;

import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.generation.api.GenerationApi;
import com.andy.recallify.study.api.StudyItemProgress;
import com.andy.recallify.study.api.StudyKind;
import com.andy.recallify.study.api.StudyProgressApi;
import com.andy.recallify.content.model.Mcq;
import com.andy.recallify.content.model.Set;
import com.andy.recallify.content.dto.McqDto;
import com.andy.recallify.content.dto.OptionDto;
import com.andy.recallify.content.repository.McqRepository;
import com.andy.recallify.content.repository.SetRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.andy.recallify.generation.api.GenerationFailedException;
import com.fasterxml.jackson.core.JsonProcessingException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@Service
public class McqService {

    private final McqRepository mcqRepository;
    private final SetRepository setRepository;
    private final GenerationApi generationApi;
    private final McqParser mcqParser;
    private final StudyProgressApi studyProgressApi;
    private final ContentSetLookupApi contentSetLookup;

    @Autowired
    public McqService(McqRepository mcqRepository, SetRepository setRepository, GenerationApi generationApi, McqParser mcqParser, StudyProgressApi studyProgressApi, ContentSetLookupApi contentSetLookup) {
        this.mcqRepository = mcqRepository;
        this.setRepository = setRepository;
        this.generationApi = generationApi;
        this.mcqParser = mcqParser;
        this.studyProgressApi = studyProgressApi;
        this.contentSetLookup = contentSetLookup;
    }

    public void generateAndSaveMcqsFromPdf(Long mcqSetId, MultipartFile file, Long count, String level, Long userId) throws Exception {
        contentSetLookup.requireOwner(mcqSetId, userId);
        Set set = setRepository.findById(mcqSetId)
                .orElseThrow(() -> new NotFoundException("Set not found"));

        String extractedText = generationApi.extractTextFromPdf(file);

        String rawJson = generationApi.generateMcqs(extractedText, count, level, userId);

        List<Mcq> mcqs;
        try {
            mcqs = mcqParser.parse(rawJson, set);  // attach set to each item
        } catch (JsonProcessingException e) {
            throw new GenerationFailedException(GenerationFailedException.Kind.INVALID_OUTPUT, "Generated content did not match the expected shape");
        }

        studyProgressApi.initialize(StudyKind.MCQ, mcqRepository.saveAll(mcqs).stream().map(Mcq::getId).toList());
    }

    public List<McqDto> getMcqs(Long setId, Long userId) {
        contentSetLookup.requireOwnerOrPublic(setId, userId);
        List<Mcq> mcqs = mcqRepository.findBySetId(setId);
        Map<Long, StudyItemProgress> progress = studyProgressApi.progress(StudyKind.MCQ, mcqs.stream().map(Mcq::getId).toList());
        return mcqs.stream()
                .map(mcq -> toDto(mcq, progress.get(mcq.getId())))
                .toList();
    }

    private McqDto toDto(Mcq m, StudyItemProgress mcqSRS) {
        int ans = m.getAnswer(); // 1..4
        List<OptionDto> options = List.of(
                new OptionDto("A", m.getOption1(), ans == 1, m.getExplanation1()),
                new OptionDto("B", m.getOption2(), ans == 2, m.getExplanation2()),
                new OptionDto("C", m.getOption3(), ans == 3, m.getExplanation3()),
                new OptionDto("D", m.getOption4(), ans == 4, m.getExplanation4())
        );

        if (mcqSRS == null) throw new NotFoundException("MCQ not found");

        return new McqDto(m.getId(), m.getQuestion(), "", options,
                            mcqSRS.intervalHours(), mcqSRS.ef(), mcqSRS.repetitions(), mcqSRS.state());
    }

    @Transactional
    public void updateMcqSRS(Long mcqId, int grade, Long userId) {
        Mcq mcq = mcqRepository.findById(mcqId)
                .orElseThrow(() -> new NotFoundException("MCQ not found"));
        contentSetLookup.requireOwner(mcq.getSet().getId(), userId);
        studyProgressApi.review(StudyKind.MCQ, mcqId, grade);
    }
}
