package com.andy.recallify.features.user.service;

import com.andy.recallify.features.user.dto.UpdateUserRequest;
import com.andy.recallify.features.user.model.PasswordResetCode;
import com.andy.recallify.features.user.model.User;
import com.andy.recallify.features.user.repository.PasswordResetCodeRepository;
import com.andy.recallify.features.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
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
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {
    @Mock private UserRepository userRepository;
    @Mock private PasswordResetCodeRepository passwordResetCodeRepository;
    @Mock private Mailer mailer;
    @InjectMocks private UserService userService;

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
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Email already in use");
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
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Incorrect email or password");
        assertThatThrownBy(() -> userService.login("missing@example.com", "CorrectHorse9"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Incorrect email or password");
    }

    @Test
    void updateUserChangesNameAndEmail() {
        User user = newUser();
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(userRepository.findByEmail("new@example.com")).thenReturn(Optional.empty());
        when(userRepository.save(user)).thenReturn(user);

        userService.updateUser("user@example.com",
                new UpdateUserRequest(" New Name ", " new@example.com ", null, null));

        assertThat(user.getName()).isEqualTo("New Name");
        assertThat(user.getEmail()).isEqualTo("new@example.com");
    }

    @Test
    void updateUserRejectsUnknownUserAndDuplicateEmail() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.updateUser("missing@example.com",
                new UpdateUserRequest("Name", null, null, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");

        User user = newUser();
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(userRepository.findByEmail("taken@example.com")).thenReturn(Optional.of(newUser()));
        assertThatThrownBy(() -> userService.updateUser("user@example.com",
                new UpdateUserRequest(null, "taken@example.com", null, null)))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Email is already registered.");
    }

    @Test
    void updateUserChangesPasswordOnlyAfterCurrentPasswordAndPolicyChecks() {
        User user = newUser();
        user.setPassword(UserService.hashPassword("CorrectHorse9"));
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> userService.updateUser("user@example.com",
                new UpdateUserRequest(null, null, null, "NewCorrect9")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Current password");
        assertThatThrownBy(() -> userService.updateUser("user@example.com",
                new UpdateUserRequest(null, null, "WrongHorse9", "NewCorrect9")))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Incorrect current password.");
        assertThatThrownBy(() -> userService.updateUser("user@example.com",
                new UpdateUserRequest(null, null, null, "lowercase123")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("one capital letter");

        userService.updateUser("user@example.com",
                new UpdateUserRequest(null, null, "CorrectHorse9", "NewCorrect9"));
        assertThat(UserService.matches("NewCorrect9", user.getPassword())).isTrue();
    }

    @Test
    void sendResetCodeReplacesCodesAndEmailsTheGeneratedCode() {
        User user = newUser();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        userService.sendResetCode(user.getEmail());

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
    }

    @Test
    void sendResetCodeRejectsUnknownEmail() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.sendResetCode("missing@example.com"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
        verifyNoInteractions(passwordResetCodeRepository, mailer);
    }

    @Test
    void verifyResetCodeAcceptsCurrentCodeAndRejectsInvalidCodes() {
        User user = newUser();
        PasswordResetCode code = activeCode(user, "123456");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordResetCodeRepository.findTopByUserOrderByCreatedAtDesc(user)).thenReturn(Optional.of(code));

        userService.verifyResetCode(" USER@example.com ", "123456");
        assertThatThrownBy(() -> userService.verifyResetCode(user.getEmail(), "bad"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Invalid code format");
        assertThatThrownBy(() -> userService.verifyResetCode(user.getEmail(), "654321"))
                .isInstanceOf(IllegalStateException.class).hasMessage("Invalid or expired code");

        code.setUsed(true);
        assertThatThrownBy(() -> userService.verifyResetCode(user.getEmail(), "123456"))
                .isInstanceOf(IllegalStateException.class).hasMessage("Invalid or expired code");
        code.setUsed(false);
        code.setExpiresAt(Instant.now().minusSeconds(1));
        assertThatThrownBy(() -> userService.verifyResetCode(user.getEmail(), "123456"))
                .isInstanceOf(IllegalStateException.class).hasMessage("Invalid or expired code");
    }

    @Test
    void verifyResetCodeRejectsMissingUserOrCode() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.verifyResetCode("missing@example.com", "123456"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");

        User user = newUser();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordResetCodeRepository.findTopByUserOrderByCreatedAtDesc(user)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.verifyResetCode(user.getEmail(), "123456"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Invalid or expired code");
    }

    @Test
    void resetPasswordUpdatesPasswordAndConsumesCode() {
        User user = newUser();
        PasswordResetCode code = activeCode(user, "123456");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(passwordResetCodeRepository.findTopByUserOrderByCreatedAtDesc(user)).thenReturn(Optional.of(code));

        userService.resetPassword(" USER@example.com ", "123456", "NewCorrect9");

        assertThat(UserService.matches("NewCorrect9", user.getPassword())).isTrue();
        assertThat(code.isUsed()).isTrue();
    }

    @Test
    void resetPasswordRejectsInvalidCodePasswordOrUnknownUser() {
        assertThatThrownBy(() -> userService.resetPassword("user@example.com", "bad", "NewCorrect9"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("Invalid code format");
        assertThatThrownBy(() -> userService.resetPassword("user@example.com", "123456", "NoNumberPass"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("one number");

        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.resetPassword("missing@example.com", "123456", "NewCorrect9"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
    }

    @Test
    void saveAndValidateRefreshToken() {
        User user = newUser();
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);

        userService.saveRefreshToken(user.getEmail(), "refresh-token");

        assertThat(userService.isRefreshTokenValid(user.getEmail(), "refresh-token")).isTrue();
        assertThat(userService.isRefreshTokenValid(user.getEmail(), "other-token")).isFalse();
    }

    @Test
    void refreshTokenOperationsHandleUnknownUsers() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.saveRefreshToken("missing@example.com", "token"))
                .isInstanceOf(IllegalArgumentException.class).hasMessage("User not found");
        assertThat(userService.isRefreshTokenValid("missing@example.com", "token")).isFalse();
        userService.invalidateRefreshToken("missing@example.com");
        verify(userRepository, never()).save(any());
    }

    @Test
    void invalidateRefreshTokenClearsAndSavesExistingUser() {
        User user = newUser();
        user.setRefreshToken("refresh-token");
        when(userRepository.findByEmail(user.getEmail())).thenReturn(Optional.of(user));

        userService.invalidateRefreshToken(user.getEmail());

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
