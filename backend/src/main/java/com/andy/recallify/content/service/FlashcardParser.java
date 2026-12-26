package com.andy.recallify.content.service;

import com.andy.recallify.content.model.Flashcard;
import com.andy.recallify.content.model.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class FlashcardParser {
    public List<Flashcard> parse(String rawJson, Set set) {
        JsonMapper mapper = new JsonMapper();
        List<Flashcard> dtos = mapper.readValue(rawJson, new TypeReference<>() {});
        return dtos.stream()
                .map(dto -> {
                    Flashcard flashcard = new Flashcard();
                    flashcard.setSet(set);
                    flashcard.setFront(dto.getFront());
                    flashcard.setBack(dto.getBack());
                    return flashcard;
                })
                .toList();
    }
}
