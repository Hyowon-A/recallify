package com.andy.recallify.shared.security;

import com.andy.recallify.PostgresIT;
import com.andy.recallify.generation.service.PdfUploadService;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "JWT_SECRET_KEY=issue-33-test-secret-key-with-at-least-32-bytes",
        "gemini.api-key=test",
        "SPRING_MAIL_HOST=localhost",
        "SPRING_MAIL_PORT=25",
        "SPRING_MAIL_USERNAME=test",
        "SPRING_MAIL_PASSWORD=test"
})
@ActiveProfiles("test")
class PdfUploadLimitIT extends PostgresIT {
    @LocalServerPort private int port;
    @Autowired private UserRepository users;
    @Autowired private JwtUtil jwt;
    @MockitoBean private PdfUploadService pdf;

    @Test
    void servletAcceptsFiveMiBButRejectsOneExtraByteBeforeExtraction() throws Exception {
        User user = new User();
        user.setEmail("upload-boundary@example.com");
        user.setName("Upload Test");
        user.setPassword("unused");
        user = users.saveAndFlush(user);
        try (HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            String token = jwt.generateAccessToken(user.getId(), user.getSessionVersion());
            when(pdf.extractTextFromPdf(any())).thenReturn("extracted");
            int limit = 5 * 1024 * 1024;
            assertThat(upload(client, token, limit)).isEqualTo(200);
            assertThat(upload(client, token, limit + 1)).isEqualTo(413);
            verify(pdf).extractTextFromPdf(any());
        } finally {
            users.deleteById(user.getId());
        }
    }

    private int upload(HttpClient client, String token, int size) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/upload/pdf"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=limit-test")
                .POST(HttpRequest.BodyPublishers.concat(
                        HttpRequest.BodyPublishers.ofString("--limit-test\r\nContent-Disposition: form-data; "
                                + "name=\"file\"; filename=\"notes.pdf\"\r\nContent-Type: application/pdf\r\n\r\n"),
                        HttpRequest.BodyPublishers.ofByteArray(new byte[size]),
                        HttpRequest.BodyPublishers.ofString("\r\n--limit-test--\r\n")))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
