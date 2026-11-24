package com.andy.recallify.identity.service;

import com.andy.recallify.identity.dto.UpdateUserRequest;
import com.andy.recallify.shared.error.NotFoundException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import com.andy.recallify.identity.model.PasswordResetCode;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.repository.PasswordResetCodeRepository;
import com.andy.recallify.identity.repository.UserRepository;
import jakarta.transaction.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import org.springframework.dao.DataIntegrityViolationException;

import java.security.SecureRandom;
import java.util.UUID;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordResetCodeRepository passwordResetCodeRepository;

    private final Mailer mailer;
    private final PasswordResetRateLimiter resetRateLimiter;

    private static final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    private static final Duration RESET_CODE_TTL = Duration.ofMinutes(5);
    private static final int RESET_CODE_MAX_ATTEMPTS = 5;
    private static final int CODE_LEN = 6;
    private static final Pattern PASSWORD_PATTERN = Pattern.compile("^(?=.*[A-Z])(?=.*\\d)\\S{10,}$");
    private static final String PASSWORD_POLICY_ERROR =
            "Password must be 10+ characters with one capital letter and one number.";

    @Autowired
    public UserService(UserRepository userRepository, PasswordResetCodeRepository passwordResetCodeRepository, Mailer mailer, PasswordResetRateLimiter resetRateLimiter) {
        this.userRepository = userRepository;
        this.passwordResetCodeRepository = passwordResetCodeRepository;
        this.mailer = mailer;
        this.resetRateLimiter = resetRateLimiter;
    }

    public static String hashPassword(String plainPassword) {
        return encoder.encode(plainPassword);
    }

    public static boolean matches(String plainPassword, String hashedPassword) {
        return encoder.matches(plainPassword, hashedPassword);
    }

    public User addNewUser(User user) {
        requireValidPassword(user.getPassword());
        user.setEmail(normalizeEmail(user.getEmail()));
        user.setName(user.getName().trim());
        if (userRepository.findByEmail(user.getEmail()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email already in use");
        }
        user.setPassword(hashPassword(user.getPassword()));
        userRepository.save(user);
        return user;
    }

    public User login(String email, String password) {
        return userRepository.findByEmail(normalizeEmail(email))
                .filter(user -> password != null && matches(password, user.getPassword()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Incorrect email or password"));
    }

    public User loginWithGoogle(String email, String name) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        String displayName = name != null && !name.isBlank() ? name : normalizedEmail.substring(0, normalizedEmail.indexOf('@'));
        // Signup doesn't verify email ownership, so a squatter may know an existing account's password; Google proves ownership.
        User user = userRepository.findByEmail(normalizedEmail).orElseGet(User::new);
        user.setEmail(normalizedEmail);
        if (user.getName() == null || user.getName().isBlank()) user.setName(displayName);
        user.setPassword(hashPassword(UUID.randomUUID().toString()));
        user.setRefreshToken(null);
        user.incrementSessionVersion();
        try {
            return userRepository.save(user);
        } catch (DataIntegrityViolationException e) { // concurrent first sign-in
            return userRepository.findByEmail(normalizedEmail).orElseThrow(() -> e);
        }
    }

    @Transactional
    public User updateUser(Long userId, UpdateUserRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));

        String newEmail = normalizeEmail(request.email());
        if (!newEmail.isEmpty() && !newEmail.equals(user.getEmail())) {
            throw new IllegalArgumentException("Email changes are not allowed.");
        }
        boolean changingPassword = request.newPassword() != null && !request.newPassword().trim().isEmpty();
        if (changingPassword) {
            if (request.currentPassword() == null || request.currentPassword().trim().isEmpty()) {
                throw new IllegalArgumentException("Current password is required to change password.");
            }
            if (!matches(request.currentPassword(), user.getPassword())) {
                throw new IllegalArgumentException("Incorrect current password.");
            }
        }

        if (request.name() != null && !request.name().trim().isEmpty()) {
            user.setName(request.name().trim());
        }

        if (changingPassword) {
            String newPassword = request.newPassword().trim();
            requireValidPassword(newPassword);
            user.setPassword(hashPassword(newPassword));
            user.setRefreshToken(null);
            user.incrementSessionVersion();
        }
        userRepository.save(user);
        return user;
    }

    @Transactional
    public void sendResetCode(String email, String ip) {
        String normalizedEmail = normalizeEmail(email);
        if (!resetRateLimiter.allowSend(normalizedEmail, ip)) return;
        User user = userRepository.findByEmail(normalizedEmail).orElse(null);
        if (user == null) return;

        passwordResetCodeRepository.deleteByUser(user);

        String code = generateNumericCode(CODE_LEN);
        var resetCode = new PasswordResetCode();
        resetCode.setUser(user);
        resetCode.setHashedCode(hashPassword(code));
        resetCode.setExpiresAt(Instant.now().plus(RESET_CODE_TTL));
        passwordResetCodeRepository.save(resetCode);

        mailer.send(
                user.getEmail(),
                "Recallify - Password Reset Code",
                """
                Hi %s,

                Your password reset code is: %s
                It expires in %d minutes.

                If you didn't request this, please ignore this email.
                """.formatted(user.getName(), code, RESET_CODE_TTL.toMinutes())
        );
    }

    private String generateNumericCode(int len) {
        var random = new SecureRandom();
        int bound = (int) Math.pow(10, len);
        return String.format("%0" + len + "d", random.nextInt(bound));
    }

    private static void requireValidPassword(String password) {
        if (password == null || !PASSWORD_PATTERN.matcher(password).matches()) {
            throw new IllegalArgumentException(PASSWORD_POLICY_ERROR);
        }
    }

    @Transactional
    public boolean verifyResetCode(String email, String code, String ip) {
        String normalizedEmail = normalizeEmail(email);
        if (!resetRateLimiter.allowVerification(normalizedEmail, ip)) return false;
        User user = userRepository.findByEmail(normalizedEmail).orElse(null);
        if (user == null) return false;
        PasswordResetCode resetCode = passwordResetCodeRepository.findTopByUserOrderByCreatedAtDesc(user).orElse(null);
        if (resetCode == null) return false;
        if (isValidResetCode(resetCode, code)) return true;
        recordFailedAttempt(resetCode);
        return false;
    }

    @Transactional
    public boolean resetPassword(String email, String code, String newPassword, String ip) {
        String normalizedEmail = normalizeEmail(email);
        if (!resetRateLimiter.allowVerification(normalizedEmail, ip)) return false;
        String normalizedPassword = newPassword == null ? "" : newPassword.trim();
        requireValidPassword(normalizedPassword);

        User user = userRepository.findByEmail(normalizedEmail).orElse(null);
        if (user == null) return false;
        PasswordResetCode resetCode = passwordResetCodeRepository.findTopByUserOrderByCreatedAtDesc(user).orElse(null);
        if (resetCode == null) return false;
        if (!isValidResetCode(resetCode, code)) {
            recordFailedAttempt(resetCode);
            return false;
        }

        user.setPassword(hashPassword(normalizedPassword));
        user.setRefreshToken(null);
        user.incrementSessionVersion();
        resetCode.setUsed(true);
        return true;
    }

    private static String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean isValidResetCode(PasswordResetCode resetCode, String code) {
        String normalizedCode = code == null ? "" : code.trim();
        return !resetCode.isUsed()
                && resetCode.getFailedAttempts() < RESET_CODE_MAX_ATTEMPTS
                && resetCode.getExpiresAt().isAfter(Instant.now())
                && normalizedCode.matches("\\d{6}")
                && matches(normalizedCode, resetCode.getHashedCode());
    }

    private void recordFailedAttempt(PasswordResetCode resetCode) {
        if (!resetCode.isUsed() && resetCode.getExpiresAt().isAfter(Instant.now())) {
            resetCode.setFailedAttempts(resetCode.getFailedAttempts() + 1);
            if (resetCode.getFailedAttempts() >= RESET_CODE_MAX_ATTEMPTS) resetCode.setUsed(true);
            passwordResetCodeRepository.save(resetCode);
        }
    }

    @Transactional
    public void saveRefreshToken(Long userId, String refreshToken) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));

        user.setRefreshToken(refreshToken);
        userRepository.save(user);
    }

    public Long sessionVersionForRefreshToken(Long userId, String token) {
        return userRepository.findById(userId)
                .filter(user -> token != null && token.equals(user.getRefreshToken()))
                .map(User::getSessionVersion)
                .orElse(null);
    }

    /** Deletes the account; the schema's ON DELETE CASCADE removes folders, sets, cards, SRS rows, scores and reset codes. */
    @Transactional
    public void deleteUser(Long userId) {
        userRepository.deleteById(userId);
    }

    @Transactional
    public void invalidateRefreshToken(Long userId) {
        userRepository.findById(userId).ifPresent(u -> {
            u.setRefreshToken(null);
            userRepository.save(u);
        });
    }
}
