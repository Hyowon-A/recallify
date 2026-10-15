package com.andy.recallify.features.generation.service;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PdfUploadServiceTest {
    private final PdfUploadService service = new PdfUploadService();

    @Test
    void reportsInvalidPdf() {
        MockMultipartFile file = new MockMultipartFile("file", "notes.pdf", "application/pdf", new byte[]{1, 2, 3});

        assertThatThrownBy(() -> service.extractTextFromPdf(file))
                .isInstanceOf(RuntimeException.class)
                .hasMessage("Failed to extract text from PDF");
    }
}
