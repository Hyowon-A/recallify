package com.andy.recallify.identity.controller;

import com.andy.recallify.PostgresIT;
import com.andy.recallify.identity.model.PasswordResetCode;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.repository.PasswordResetCodeRepository;
import com.andy.recallify.identity.repository.UserRepository;
import com.andy.recallify.identity.service.Mailer;
import com.andy.recallify.identity.service.UserService;
import com.andy.recallify.shared.security.JwtUtil;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "JWT_SECRET_KEY=issue-31-test-secret-key-with-at-least-32-bytes",
        "gemini.api-key=test",
        "SPRING_MAIL_HOST=localhost",
        "SPRING_MAIL_PORT=25",
        "SPRING_MAIL_USERNAME=test",
        "SPRING_MAIL_PASSWORD=test"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PasswordResetSecurityIT extends PostgresIT {
    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordResetCodeRepository passwordResetCodeRepository;
    @Autowired private JwtUtil jwtUtil;
    @MockitoBean private Mailer mailer;

    @Test
    void sendResponseDoesNotRevealWhetherEmailExists() throws Exception {
        user("known@example.com");

        MvcResult known = mockMvc.perform(post("/api/user/sendResetCode")
                        .contentType(MediaType.APPLICATION_JSON).content("known@example.com"))
                .andExpect(status().isOk()).andReturn();
        MvcResult unknown = mockMvc.perform(post("/api/user/sendResetCode")
                        .contentType(MediaType.APPLICATION_JSON).content("missing@example.com"))
                .andExpect(status().isOk()).andReturn();

        assertThat(known.getResponse().getContentAsString()).isEqualTo(unknown.getResponse().getContentAsString());
        verify(mailer).send(eq("known@example.com"), eq("Recallify - Password Reset Code"), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void lockoutInvalidatesCodeAndResendAllowsOneSuccessfulReset() throws Exception {
        User user = user("reset@example.com");
        String oldAccessToken = jwtUtil.generateAccessToken(user.getId(), user.getSessionVersion());
        String oldRefreshToken = jwtUtil.generateRefreshToken(user.getId());
        user.setRefreshToken(oldRefreshToken);
        userRepository.saveAndFlush(user);
        PasswordResetCode firstCode = resetCode(user, "123456");
        passwordResetCodeRepository.saveAndFlush(firstCode);

        for (int i = 0; i < 5; i++) verifyCode(user.getEmail(), "000000").andExpect(status().isBadRequest());
        assertThat(firstCode.getFailedAttempts()).isEqualTo(5);
        assertThat(firstCode.isUsed()).isTrue();
        String genericError = verifyCode(user.getEmail(), "123456").andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();
        assertThat(verifyCode("missing@example.com", "123456").andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString()).isEqualTo(genericError);

        mockMvc.perform(post("/api/user/sendResetCode")
                        .contentType(MediaType.APPLICATION_JSON).content(user.getEmail()))
                .andExpect(status().isOk());
        var latestCode = passwordResetCodeRepository.findTopByUserOrderByCreatedAtDesc(user).orElseThrow();
        assertThat(latestCode.getId()).isNotEqualTo(firstCode.getId());

        org.mockito.ArgumentCaptor<String> body = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(mailer).send(eq(user.getEmail()), eq("Recallify - Password Reset Code"), body.capture());
        var matcher = Pattern.compile("code is: (\\d{6})").matcher(body.getValue());
        assertThat(matcher.find()).isTrue();
        String resentCode = matcher.group(1);

        verifyCode(user.getEmail(), resentCode).andExpect(status().isOk());
        mockMvc.perform(put("/api/user/resetPassword").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"code\":\"%s\",\"newPassword\":\"NewCorrect9\"}"
                                .formatted(user.getEmail(), resentCode)))
                .andExpect(status().isOk());
        assertThat(UserService.matches("NewCorrect9", userRepository.findByEmail(user.getEmail()).orElseThrow().getPassword())).isTrue();
        assertThat(latestCode.isUsed()).isTrue();
        mockMvc.perform(post("/api/user/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"%s\"}".formatted(oldRefreshToken)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/folder/my").header(HttpHeaders.AUTHORIZATION, "Bearer " + oldAccessToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedPasswordChangeReplacesRefreshSession() throws Exception {
        User user = user("change@example.com");
        user.setPassword(UserService.hashPassword("CorrectHorse9"));
        String oldRefreshToken = jwtUtil.generateRefreshToken(user.getId());
        user.setRefreshToken(oldRefreshToken);
        userRepository.saveAndFlush(user);
        String accessToken = jwtUtil.generateAccessToken(user.getId(), user.getSessionVersion());

        MvcResult result = mockMvc.perform(put("/api/user/edit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"CorrectHorse9\",\"newPassword\":\"NewCorrect9\"}"))
                .andExpect(status().isOk()).andReturn();
        var tokens = new com.fasterxml.jackson.databind.ObjectMapper().readTree(result.getResponse().getContentAsString());
        String newAccessToken = tokens.get("accessToken").asText();
        String newRefreshToken = tokens.get("refreshToken").asText();

        assertThat(newRefreshToken).isNotEqualTo(oldRefreshToken);
        mockMvc.perform(get("/api/folder/my").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/folder/my").header(HttpHeaders.AUTHORIZATION, "Bearer " + newAccessToken))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/user/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"%s\"}".formatted(oldRefreshToken)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/user/refresh").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"%s\"}".formatted(newRefreshToken)))
                .andExpect(status().isOk());
    }

    @Test
    void profileEditRejectsEmailChanges() throws Exception {
        User user = user("fixed@example.com");
        String accessToken = jwtUtil.generateAccessToken(user.getId(), user.getSessionVersion());

        mockMvc.perform(put("/api/user/edit")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new@example.com\"}"))
                .andExpect(status().isBadRequest());

        assertThat(userRepository.findByEmail("fixed@example.com")).isPresent();
        assertThat(userRepository.findByEmail("new@example.com")).isEmpty();
    }

    private ResultActions verifyCode(String email, String code) throws Exception {
        return mockMvc.perform(post("/api/user/verifyResetCode").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"code\":\"%s\"}".formatted(email, code)));
    }

    private User user(String email) {
        User user = new User();
        user.setEmail(email);
        user.setName("Test User");
        user.setPassword("test-password");
        return userRepository.saveAndFlush(user);
    }

    private PasswordResetCode resetCode(User user, String plainCode) {
        PasswordResetCode code = new PasswordResetCode();
        code.setUser(user);
        code.setHashedCode(UserService.hashPassword(plainCode));
        code.setExpiresAt(Instant.now().plusSeconds(300));
        return code;
    }
}
