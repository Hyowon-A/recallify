package com.andy.recallify.identity.service;

import org.springframework.web.server.ResponseStatusException;
import com.andy.recallify.identity.dto.UpdateUserRequest;
import com.andy.recallify.identity.model.PasswordResetCode;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.repository.PasswordResetCodeRepository;
import com.andy.recallify.identity.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {
    @Mock private UserRepository userRepository;
    @Mock private PasswordResetCodeRepository passwordResetCodeRepository;
    @Mock private Mailer mailer;
    @Mock private PasswordResetRateLimiter resetRateLimiter;
    @InjectMocks private UserService userService;

    @BeforeEach
    void allowResetAttemptsByDefault() {
        lenient().when(resetRateLimiter.allowSend(anyString(), anyString())).thenReturn(true);
        lenient().when(resetRateLimiter.allowVerification(anyString(), anyString())).thenReturn(true);
    }

    @Test
    void hashPasswordAndMatchesUseHashedValues() {
        String hash = UserService.hashPassword("CorrectHorse9");

        assertThat(hash).isNotEqualTo("CorrectHorse9");
        assertThat(UserService.matches("CorrectHorse9", hash)).isTrue();
        assertThat(UserService.matches("WrongHorse9", hash)).isFalse();
    }

    @Test
    void googleLoginCreatesUserWithNameFallback() {
        when(userRepository.findByEmail("a.b@gmail.com")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        User user = userService.loginWithGoogle(" A.B@Gmail.com ", null);

        assertThat(user.getEmail()).isEqualTo("a.b@gmail.com");
        assertThat(user.getName()).isEqualTo("a.b");
    }

    @Test
    void googleLoginTakesOverExistingAccountAndClearsOldCredentials() {
        User existing = newUser();
        existing.setEmail("a@gmail.com");
        existing.setPassword(UserService.hashPassword("SquatterPw1"));
        existing.setRefreshToken("old");
        when(userRepository.findByEmail("a@gmail.com")).thenReturn(Optional.of(existing));
        when(userRepository.save(existing)).thenReturn(existing);

        User user = userService.loginWithGoogle("a@gmail.com", "A");

        assertThat(user.getRefreshToken()).isNull();
        assertThat(UserService.matches("SquatterPw1", user.getPassword())).isFalse();
    }

    @Test
    void signupRejectsPasswordsThatDoNotMeetPolicy() {
        User user = newUser();
        user.setPassword("short1");

        assertThatThrownBy(() -> userService.addNewUser(user))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("10+ characters");
        verifyNoInteractions(userRepository);
    }

    @Test
    void signupStoresAcceptedPasswordAsHash() {
        User user = newUser();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.empty());
        when(userRepository.save(user)).thenReturn(user);

        assertThat(userService.addNewUser(user)).isSameAs(user);
        assertThat(UserService.matches("CorrectHorse9", user.getPassword())).isTrue();
    }

    @Test
    void signupRejectsExistingEmail() {
        User user = newUser();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(newUser()));

        assertThatThrownBy(() -> userService.addNewUser(user))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("409")
                .hasMessageContaining("Email already in use");
        verify(userRepository, never()).save(any());
    }

    @Test
    void loginReturnsUserForMatchingPassword() {
        User user = newUser();
        user.setPassword(UserService.hashPassword("CorrectHorse9"));
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        assertThat(userService.login(user.getEmail(), "CorrectHorse9")).isSameAs(user);
    }

    @Test
    void loginRejectsWrongPasswordAndUnknownEmail() {
        User user = newUser();
        user.setPassword(UserService.hashPassword("CorrectHorse9"));
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.login(user.getEmail(), "WrongHorse9"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("401").hasMessageContaining("Incorrect email or password");
        assertThatThrownBy(() -> userService.login("missing@example.com", "CorrectHorse9"))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("401");
        assertThatThrownBy(() -> userService.login(user.getEmail(), null))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("401");
    }

    @Test
    void emailIsTrimmedAndLowercasedAtSignupAndLogin() {
        User signup = new User();
        signup.setName(" Andy ");
        signup.setEmail("  Andy@Example.COM ");
        signup.setPassword("CorrectHorse9");
        when(userRepository.findByEmail("andy@example.com")).thenReturn(Optional.empty());
        when(userRepository.save(signup)).thenReturn(signup);

        User saved = userService.addNewUser(signup);

        assertThat(saved.getEmail()).isEqualTo("andy@example.com");
        assertThat(saved.getName()).isEqualTo("Andy");
        when(userRepository.findByEmail("andy@example.com")).thenReturn(Optional.of(saved));
        assertThat(userService.login(" ANDY@example.com ", "CorrectHorse9")).isSameAs(saved);
    }

    @Test
    void updateUserRejectsEmailChanges() {
        User user = newUser();
        user.setRefreshToken("old-refresh-token");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.updateUser(1L,
                new UpdateUserRequest(" New Name ", " new@example.com ", "CorrectHorse9", null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Email changes are not allowed.");

        assertThat(user.getName()).isEqualTo("User");
        assertThat(user.getEmail()).isEqualTo("user@example.com");
        assertThat(user.getRefreshToken()).isEqualTo("old-refresh-token");
        verify(userRepository, never()).save(any());
    }

    @Test
    void updateUserRejectsUnknownUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.updateUser(1L,
                new UpdateUserRequest("Name", null, null, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
    }

    @Test
    void updateUserChangesPasswordOnlyAfterCurrentPasswordAndPolicyChecks() {
        User user = newUser();
        user.setPassword(UserService.hashPassword("CorrectHorse9"));
        user.setRefreshToken("old-refresh-token");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.updateUser(1L,
                new UpdateUserRequest(null, null, null, "NewCorrect9")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Current password");
        assertThatThrownBy(() -> userService.updateUser(1L,
                new UpdateUserRequest(null, null, "WrongHorse9", "NewCorrect9")))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Incorrect current password.");
        assertThatThrownBy(() -> userService.updateUser(1L,
                new UpdateUserRequest(null, null, "CorrectHorse9", "lowercase123")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("one capital letter");

        userService.updateUser(1L,
                new UpdateUserRequest(null, null, "CorrectHorse9", "NewCorrect9"));
        assertThat(UserService.matches("NewCorrect9", user.getPassword())).isTrue();
        assertThat(user.getRefreshToken()).isNull();
        assertThat(user.getSessionVersion()).isEqualTo(1);
    }

    @Test
    void sendResetCodeReplacesCodesAndEmailsTheGeneratedCode() {
        User user = newUser();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        userService.sendResetCode(user.getEmail(), "127.0.0.1");

        ArgumentCaptor<PasswordResetCode> codeCaptor = ArgumentCaptor.forClass(PasswordResetCode.class);
        verify(passwordResetCodeRepository).deleteByUser(user);
        verify(passwordResetCodeRepository).save(codeCaptor.capture());
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);
        verify(mailer).send(eq(user.getEmail()), eq("Recallify - Password Reset Code"), bodyCaptor.capture());
        Matcher matcher = Pattern.compile("code is: (\\d{6})").matcher(bodyCaptor.getValue());
        assertThat(matcher.find()).isTrue();
        assertThat(UserService.matches(matcher.group(1), codeCaptor.getValue().getHashedCode())).isTrue();
        assertThat(codeCaptor.getValue().getExpiresAt()).isAfter(Instant.now());
        assertThat(codeCaptor.getValue().isUsed()).isFalse();
        assertThat(codeCaptor.getValue().getFailedAttempts()).isZero();
    }

    @Test
    void sendResetCodeRejectsUnknownEmail() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        userService.sendResetCode("missing@example.com", "127.0.0.1");
        verifyNoInteractions(passwordResetCodeRepository, mailer);
    }

    @Test
    void verifyResetCodeAcceptsCurrentCodeAndRejectsInvalidCodes() {
        User user = newUser();
        PasswordResetCode code = activeCode(user, "123456");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordResetCodeRepository.findTopByUserOrderByCreatedAtDesc(user)).thenReturn(Optional.of(code));

        assertThat(userService.verifyResetCode(" USER@example.com ", "123456", "127.0.0.1")).isTrue();
        assertThat(userService.verifyResetCode(user.getEmail(), "bad", "127.0.0.1")).isFalse();
        assertThat(userService.verifyResetCode(user.getEmail(), "654321", "127.0.0.1")).isFalse();
        assertThat(code.getFailedAttempts()).isEqualTo(2);

        code.setUsed(true);
        assertThat(userService.verifyResetCode(user.getEmail(), "123456", "127.0.0.1")).isFalse();
        code.setUsed(false);
        code.setExpiresAt(Instant.now().minusSeconds(1));
        assertThat(userService.verifyResetCode(user.getEmail(), "123456", "127.0.0.1")).isFalse();
    }

    @Test
    void verifyResetCodeRejectsMissingUserOrCode() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        assertThat(userService.verifyResetCode("missing@example.com", "123456", "127.0.0.1")).isFalse();

        User user = newUser();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordResetCodeRepository.findTopByUserOrderByCreatedAtDesc(user)).thenReturn(Optional.empty());
        assertThat(userService.verifyResetCode(user.getEmail(), "123456", "127.0.0.1")).isFalse();
    }

    @Test
    void resetPasswordUpdatesPasswordAndConsumesCode() {
        User user = newUser();
        user.setRefreshToken("old-refresh-token");
        PasswordResetCode code = activeCode(user, "123456");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordResetCodeRepository.findTopByUserOrderByCreatedAtDesc(user)).thenReturn(Optional.of(code));

        assertThat(userService.resetPassword(" USER@example.com ", "123456", "NewCorrect9", "127.0.0.1")).isTrue();

        assertThat(UserService.matches("NewCorrect9", user.getPassword())).isTrue();
        assertThat(user.getRefreshToken()).isNull();
        assertThat(user.getSessionVersion()).isEqualTo(1);
        assertThat(userService.sessionVersionForRefreshToken(1L, "old-refresh-token")).isNull();
        assertThat(code.isUsed()).isTrue();
    }

    @Test
    void resetPasswordRejectsInvalidCodePasswordOrUnknownUser() {
        assertThat(userService.resetPassword("user@example.com", "bad", "NewCorrect9", "127.0.0.1")).isFalse();
        assertThatThrownBy(() -> userService.resetPassword("user@example.com", "123456", "NoNumberPass", "127.0.0.1"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("one number");

        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        assertThat(userService.resetPassword("missing@example.com", "123456", "NewCorrect9", "127.0.0.1")).isFalse();
    }

    @Test
    void resetCodeIsInvalidatedAfterFiveWrongAttempts() {
        User user = newUser();
        PasswordResetCode code = activeCode(user, "123456");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordResetCodeRepository.findTopByUserOrderByCreatedAtDesc(user)).thenReturn(Optional.of(code));

        for (int attempt = 0; attempt < 5; attempt++) {
            assertThat(userService.verifyResetCode(user.getEmail(), "000000", "127.0.0.1")).isFalse();
        }

        assertThat(code.getFailedAttempts()).isEqualTo(5);
        assertThat(code.isUsed()).isTrue();
        assertThat(userService.verifyResetCode(user.getEmail(), "123456", "127.0.0.1")).isFalse();
        verify(passwordResetCodeRepository, times(5)).save(code);
    }

    @Test
    void saveAndValidateRefreshToken() {
        User user = newUser();
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);

        userService.saveRefreshToken(1L, "refresh-token");

        assertThat(userService.sessionVersionForRefreshToken(1L, "refresh-token")).isZero();
        assertThat(userService.sessionVersionForRefreshToken(1L, "other-token")).isNull();
    }

    @Test
    void refreshTokenOperationsHandleUnknownUsers() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.saveRefreshToken(1L, "token"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
        assertThat(userService.sessionVersionForRefreshToken(1L, "token")).isNull();
        userService.invalidateRefreshToken(1L);
        verify(userRepository, never()).save(any());
    }

    @Test
    void invalidateRefreshTokenClearsAndSavesExistingUser() {
        User user = newUser();
        user.setRefreshToken("refresh-token");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        userService.invalidateRefreshToken(1L);

        assertThat(user.getRefreshToken()).isNull();
        verify(userRepository).save(user);
    }

    private static User newUser() {
        User user = new User();
        user.setEmail("user@example.com");
        user.setName("User");
        user.setPassword("CorrectHorse9");
        return user;
    }

    private static PasswordResetCode activeCode(User user, String plainCode) {
        PasswordResetCode code = new PasswordResetCode();
        code.setUser(user);
        code.setHashedCode(UserService.hashPassword(plainCode));
        code.setExpiresAt(Instant.now().plusSeconds(300));
        code.setUsed(false);
        return code;
    }
}
