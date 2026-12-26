package com.andy.recallify.content.service;

import com.andy.recallify.content.model.Mcq;
import com.andy.recallify.content.model.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class McqParser {
    public List<Mcq> parse(String rawJson, Set set) {
        JsonMapper mapper = new JsonMapper();
        List<Mcq> dtos = mapper.readValue(rawJson, new TypeReference<>() {});
        return dtos.stream()
                .map(dto -> {
                    Mcq mcq = new Mcq();
                    mcq.setSet(set);
                    mcq.setQuestion(dto.getQuestion());
                    mcq.setOption1(dto.getOption1());
                    mcq.setExplanation1(dto.getExplanation1());
                    mcq.setOption2(dto.getOption2());
                    mcq.setExplanation2(dto.getExplanation2());
                    mcq.setOption3(dto.getOption3());
                    mcq.setExplanation3(dto.getExplanation3());
                    mcq.setOption4(dto.getOption4());
                    mcq.setExplanation4(dto.getExplanation4());
                    mcq.setAnswer(dto.getAnswer());
                    return mcq;
                })
                .toList();
    }
}
