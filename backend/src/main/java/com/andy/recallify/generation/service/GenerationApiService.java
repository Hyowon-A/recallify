package com.andy.recallify.generation.service;

import com.andy.recallify.generation.api.GenerationApi;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class GenerationApiService implements GenerationApi {
    private final GeminiService geminiService;
    private final PdfUploadService pdfUploadService;

    public GenerationApiService(GeminiService geminiService, PdfUploadService pdfUploadService) {
        this.geminiService = geminiService;
        this.pdfUploadService = pdfUploadService;
    }

    @Override public String extractTextFromPdf(MultipartFile file) { return pdfUploadService.extractTextFromPdf(file); }
    @Override public String generateMcqs(String text, Long count, String level, Long userId) throws Exception { return geminiService.generateMcqs(text, count, level, userId); }
    @Override public String generateFlashcards(String text, Long count, String level, Long userId) throws Exception { return geminiService.generateFlashcards(text, count, level, userId); }
}
