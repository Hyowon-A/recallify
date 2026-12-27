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

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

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

    /** Writes the whole body before reading, as a browser may: fails if the server cuts the upload short. */
    @Test
    void rejectedFiveMiBUploadStillGetsItsResponse() throws Exception {
        User user = new User();
        user.setEmail("upload-rejected@example.com");
        user.setName("Upload Test");
        user.setPassword("unused");
        user = users.saveAndFlush(user);
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        String token = jwt.generateAccessToken(user.getId(), user.getSessionVersion());
        when(pdf.extractTextFromPdf(any())).thenAnswer(call -> {
            started.countDown();
            release.await(20, TimeUnit.SECONDS);
            return "extracted";
        });
        try (var pool = Executors.newSingleThreadExecutor();
             HttpClient client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build()) {
            try (Socket socket = new Socket("127.0.0.1", port)) {
                var first = pool.submit(() -> upload(client, token, 1));
                assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
                socket.setSoTimeout(10_000);
                int size = 5 * 1024 * 1024;
                var out = socket.getOutputStream();
                out.write(("POST /api/upload/pdf HTTP/1.1\r\nHost: localhost\r\nAuthorization: Bearer " + token
                        + "\r\nContent-Type: multipart/form-data; boundary=x\r\nContent-Length: " + size + "\r\n\r\n").getBytes());
                for (int sent = 0; sent < size; sent += 64 * 1024) {
                    out.write(new byte[64 * 1024]);
                    Thread.sleep(10); // network pace, so socket buffers cannot hide an early close
                }
                var status = new BufferedReader(new InputStreamReader(socket.getInputStream())).readLine();
                assertThat(status).startsWith("HTTP/1.1 409");
                release.countDown();
                assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo(200);
            } finally {
                release.countDown();
            }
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
