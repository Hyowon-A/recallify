package com.andy.recallify.generation.api;

import org.springframework.web.multipart.MultipartFile;

public interface GenerationApi {
    String extractTextFromPdf(MultipartFile file);
    String generateMcqs(String text, Long count, String level, String email) throws Exception;
    String generateFlashcards(String text, Long count, String level, String email) throws Exception;
}
