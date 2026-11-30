package com.andy.recallify.shared.security;

import com.andy.recallify.PostgresIT;
import com.andy.recallify.content.api.ContentSetLookupApi;
import com.andy.recallify.content.service.FlashcardService;
import com.andy.recallify.content.service.McqService;
import com.andy.recallify.generation.service.GeminiService;
import com.andy.recallify.generation.service.PdfUploadService;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "JWT_SECRET_KEY=issue-33-test-secret-key-with-at-least-32-bytes",
        "gemini.api-key=test",
        "SPRING_MAIL_HOST=localhost",
        "SPRING_MAIL_PORT=25",
        "SPRING_MAIL_USERNAME=test",
        "SPRING_MAIL_PASSWORD=test"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RequestRateLimitSecurityIT extends PostgresIT {
    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private JwtUtil jwtUtil;
    @MockitoBean private GeminiService geminiService;
    @MockitoBean private PdfUploadService pdfUploadService;
    @MockitoBean private McqService mcqService;
    @MockitoBean private FlashcardService flashcardService;
    @MockitoBean private ContentSetLookupApi setLookup;

    @Test
    void loginIsLimitedPerIpAndReturnsGeneric429() throws Exception {
        // A different account each time, so only the per-IP limit can trip.
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/user/login").with(ip("192.0.2.10"))
                            .contentType(MediaType.APPLICATION_JSON).content(loginBody("login" + i + "@example.com")))
                    .andExpect(status().isUnauthorized());
        }
        var response = mockMvc.perform(post("/api/user/login").with(ip("192.0.2.10"))
                        .contentType(MediaType.APPLICATION_JSON).content(loginBody("login@example.com")))
                .andExpect(status().isTooManyRequests()).andReturn().getResponse();

        assertThat(response.getHeader("Retry-After")).isNotBlank();
        assertThat(response.getContentAsString()).doesNotContain("SecretPassword9", "login@example.com");
    }

    @Test
    void loginIsAlsoLimitedAcrossIpsForTheSameAccount() throws Exception {
        String body = "{\"email\":\"same-account@example.com\",\"password\":\"SecretPassword9\"}";
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/api/user/login").with(ip("198.51.100." + (i + 1)))
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/user/login").with(ip("198.51.100.20"))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void quotaEndpointIsReachableUnderApiAndReportsRemainingGenerations() throws Exception {
        String token = tokenFor("quota@example.com");
        mockMvc.perform(get("/api/generation/requestsRemaining").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remaining").value(60))
                .andExpect(jsonPath("$.limit").value(60));
        mockMvc.perform(get("/api/generation/requestsRemaining")).andExpect(status().isUnauthorized());
    }

    @Test
    void aiGenerationIsLimitedForAuthenticatedAccount() throws Exception {
        String token = tokenFor("ai-limit@example.com");
        when(geminiService.generateMcqs(anyString(), anyLong(), anyString(), anyLong())).thenReturn("[]");
        String body = "{\"text\":\"notes\",\"count\":1,\"level\":\"easy\"}";
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/ai/generateMcqs").with(ip("192.0.2.11"))
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk());
        }
        // Percent-encoded path still routes to the controller, so it must still be counted.
        mockMvc.perform(post(URI.create("/ai/generateMcq%73")).with(ip("192.0.2.11"))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isTooManyRequests());
        verify(geminiService, times(5)).generateMcqs(anyString(), anyLong(), anyString(), anyLong());
    }

    @Test
    void aiGenerationIsLimitedPerAccountAcrossIps() throws Exception {
        String token = tokenFor("ai-account-limit@example.com");
        when(geminiService.generateMcqs(anyString(), anyLong(), anyString(), anyLong())).thenReturn("[]");
        String body = "{\"text\":\"notes\",\"count\":1,\"level\":\"easy\"}";
        for (int i = 0; i < 10; i++) {
            mockMvc.perform(post("/ai/generateMcqs").with(ip("203.0.113." + (i + 1)))
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                            .contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/ai/generateMcqs").with(ip("203.0.113.50"))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void loginsDoNotSpendTheGenerationBudget() throws Exception {
        String token = tokenFor("shared-ip@example.com");
        when(geminiService.generateMcqs(anyString(), anyLong(), anyString(), anyLong())).thenReturn("[]");
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/user/login").with(ip("192.0.2.15"))
                            .contentType(MediaType.APPLICATION_JSON).content(loginBody("shared" + i + "@example.com")))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/ai/generateMcqs").with(ip("192.0.2.15"))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"notes\",\"count\":1,\"level\":\"easy\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void googleAndResetRoutesReturn429AtTheirThreshold() throws Exception {
        // path, method, per-IP threshold. Each route gets its own IP so the buckets stay independent.
        Object[][] routes = {
                {"/api/user/google", "POST", 10, "192.0.2.30"},
                {"/api/user/sendResetCode", "POST", 5, "192.0.2.31"},
                {"/api/user/verifyResetCode", "POST", 10, "192.0.2.32"},
                {"/api/user/resetPassword", "PUT", 10, "192.0.2.33"}};
        for (Object[] r : routes) {
            for (int i = 0; i <= (int) r[2]; i++) {
                var request = "PUT".equals(r[1]) ? put((String) r[0]) : post((String) r[0]);
                int status = mockMvc.perform(request.with(ip((String) r[3]))
                                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                        .andReturn().getResponse().getStatus();
                if (i < (int) r[2]) assertThat(status).as("%s request %d", r[0], i + 1).isNotEqualTo(429);
                else assertThat(status).as("%s request %d", r[0], i + 1).isEqualTo(429);
            }
        }
    }

    @Test
    void registerIsLimitedPerIp() throws Exception {
        for (int i = 0; i < 5; i++) {
            int status = mockMvc.perform(post("/api/user/register").with(ip("192.0.2.16"))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"name\":\"R\",\"email\":\"register" + i + "@example.com\",\"password\":\"SecretPassword9\"}"))
                    .andReturn().getResponse().getStatus();
            assertThat(status).isNotEqualTo(429);
        }
        mockMvc.perform(post("/api/user/register").with(ip("192.0.2.16"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"R\",\"email\":\"register-blocked@example.com\",\"password\":\"SecretPassword9\"}"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void pdfUploadAndPdfGenerationAreLimited() throws Exception {
        String token = tokenFor("pdf-limit@example.com");
        when(pdfUploadService.extractTextFromPdf(any())).thenReturn("extracted");
        MockMultipartFile file = new MockMultipartFile("file", "notes.pdf", "application/pdf", new byte[]{1});
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(multipart("/api/upload/pdf").file(file).with(ip("192.0.2.12"))
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(multipart("/api/upload/pdf").file(file).with(ip("192.0.2.12"))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isTooManyRequests());
        verify(pdfUploadService, times(5)).extractTextFromPdf(any());
    }

    @Test
    void mcqAndFlashcardPdfGenerationRoutesAreLimited() throws Exception {
        String token = tokenFor("content-pdf-limit@example.com");
        when(setLookup.resolveId(anyString())).thenReturn(1L);
        MockMultipartFile mcqFile = new MockMultipartFile("file", "notes.pdf", "application/pdf", new byte[]{1});
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(multipart("/api/mcq/generate-from-pdf").file(mcqFile)
                            .param("setId", "1").param("count", "1").param("level", "easy")
                            .with(ip("192.0.2.13")).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(multipart("/api/mcq/generate-from-pdf").file(mcqFile)
                        .param("setId", "1").param("count", "1").param("level", "easy")
                        .with(ip("192.0.2.13")).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isTooManyRequests());

        MockMultipartFile flashcardFile = new MockMultipartFile("file", "notes.pdf", "application/pdf", new byte[]{1});
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(multipart("/api/flashcard/generate-from-pdf").file(flashcardFile)
                            .param("setId", "1").param("count", "1").param("level", "easy")
                            .with(ip("192.0.2.14")).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(multipart("/api/flashcard/generate-from-pdf").file(flashcardFile)
                        .param("setId", "1").param("count", "1").param("level", "easy")
                        .with(ip("192.0.2.14")).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isTooManyRequests());
    }

    private static String loginBody(String email) {
        return "{\"email\":\"" + email + "\",\"password\":\"SecretPassword9\"}";
    }

    private String tokenFor(String email) {
        User user = new User();
        user.setEmail(email);
        user.setName("Rate Limit Test");
        user.setPassword("unused");
        user = userRepository.saveAndFlush(user);
        return jwtUtil.generateAccessToken(user.getId(), user.getSessionVersion());
    }

    private RequestPostProcessor ip(String address) {
        return request -> {
            request.setRemoteAddr(address);
            return request;
        };
    }
}
