package com.andy.recallify.identity.controller;

import com.andy.recallify.PostgresIT;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.repository.UserRepository;
import com.andy.recallify.identity.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "JWT_SECRET_KEY=issue-29-test-secret-key-with-at-least-32-bytes",
        "gemini.api-key=test",
        "SPRING_MAIL_HOST=localhost",
        "SPRING_MAIL_PORT=25",
        "SPRING_MAIL_USERNAME=test",
        "SPRING_MAIL_PASSWORD=test"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class SignupMassAssignmentIT extends PostgresIT {
    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;

    @Test
    void signupCannotOverwriteExistingUserOrSessionWithClientSuppliedFields() throws Exception {
        User existing = new User();
        existing.setName("Existing user");
        existing.setEmail("existing@example.com");
        existing.setPassword(UserService.hashPassword("OriginalPass9"));
        existing.setRefreshToken("existing-session-token");
        existing = userRepository.saveAndFlush(existing);

        mockMvc.perform(post("/api/user/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":%d,"name":"Attacker","email":"attacker@example.com","password":"AttackerPass9","refreshToken":"attacker-session-token"}
                                """.formatted(existing.getId())))
                .andExpect(status().isOk());

        User unchanged = userRepository.findById(existing.getId()).orElseThrow();
        assertThat(unchanged.getEmail()).isEqualTo("existing@example.com");
        assertThat(unchanged.getName()).isEqualTo("Existing user");
        assertThat(UserService.matches("OriginalPass9", unchanged.getPassword())).isTrue();
        assertThat(unchanged.getRefreshToken()).isEqualTo("existing-session-token");
        assertThat(userRepository.count()).isEqualTo(2);
    }
}
