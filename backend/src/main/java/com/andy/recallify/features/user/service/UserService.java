package com.andy.recallify.features.user.service;

import com.andy.recallify.features.user.dto.UpdateUserRequest;
import com.andy.recallify.features.user.model.PasswordResetCode;
import com.andy.recallify.features.user.model.User;
import com.andy.recallify.features.user.repository.PasswordResetCodeRepository;
import com.andy.recallify.features.user.repository.UserRepository;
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

    private static final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    private static final Duration RESET_CODE_TTL = Duration.ofMinutes(5);
    private static final int CODE_LEN = 6;
    private static final Pattern PASSWORD_PATTERN = Pattern.compile("^(?=.*[A-Z])(?=.*\\d)\\S{10,}$");
    private static final String PASSWORD_POLICY_ERROR =
            "Password must be 10+ characters with one capital letter and one number.";

    @Autowired
    public UserService(UserRepository userRepository, PasswordResetCodeRepository passwordResetCodeRepository, Mailer mailer) {
        this.userRepository = userRepository;
        this.passwordResetCodeRepository = passwordResetCodeRepository;
        this.mailer = mailer;
    }

    public static String hashPassword(String plainPassword) {
        return encoder.encode(plainPassword);
    }

    public static boolean matches(String plainPassword, String hashedPassword) {
        return encoder.matches(plainPassword, hashedPassword);
    }

    public User addNewUser(User user) {
        requireValidPassword(user.getPassword());
        Optional<User> userOptional = userRepository.findByEmail(user.getEmail());
        if (userOptional.isPresent()) {
            throw new IllegalArgumentException("Email already in use");
        }
        user.setPassword(hashPassword(user.getPassword()));
        userRepository.save(user);
        return user;
    }

    public User login(String email, String password) {
        Optional<User> userOptional = userRepository.findByEmail(email);
        if (userOptional.isPresent()) {
            User user = userOptional.get();
            if (!matches(password, user.getPassword())) {
                throw new IllegalArgumentException("Incorrect email or password");
            }
            return user;
        } else {
            throw new IllegalArgumentException("Incorrect email or password");
        }
    }

    public User loginWithGoogle(String email, String name) {
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        String displayName = name != null && !name.isBlank() ? name : normalizedEmail.substring(0, normalizedEmail.indexOf('@'));
        Optional<User> existing = userRepository.findByEmail(normalizedEmail);
        if (existing.isPresent()) {
            // Signup doesn't verify email ownership, so a squatter may know this password; Google proves ownership.
            User user = existing.get();
            user.setPassword(hashPassword(UUID.randomUUID().toString()));
            user.setRefreshToken(null);
            if (user.getName() == null || user.getName().isBlank()) user.setName(displayName);
            return userRepository.save(user);
        }
        User user = new User();
        user.setEmail(normalizedEmail);
        user.setName(displayName);
        user.setPassword(hashPassword(UUID.randomUUID().toString()));
        try {
            return userRepository.save(user);
        } catch (DataIntegrityViolationException e) { // concurrent first sign-in
            return userRepository.findByEmail(normalizedEmail).orElseThrow(() -> e);
        }
    }

    @Transactional
    public User updateUser(String email, UpdateUserRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        if (request.email() != null && !request.email().trim().isEmpty()) {
            String newEmail = request.email().trim();
            if (!newEmail.equals(user.getEmail()) && userRepository.findByEmail(newEmail).isPresent()) {
                throw new IllegalArgumentException("Email is already registered.");
            }
            user.setEmail(newEmail);
        }

        if (request.name() != null && !request.name().trim().isEmpty()) {
            user.setName(request.name().trim());
        }

        if (request.newPassword() != null && !request.newPassword().trim().isEmpty()) {
            String newPassword = request.newPassword().trim();
            requireValidPassword(newPassword);
            if (request.currentPassword() == null || request.currentPassword().trim().isEmpty()) {
                throw new IllegalArgumentException("Current password is required to change password.");
            }

            if (!matches(request.currentPassword(), user.getPassword())) {
                throw new IllegalArgumentException("Incorrect current password.");
            }

            user.setPassword(hashPassword(newPassword));
        }
        userRepository.save(user);
        return user;
    }

    @Transactional
    public void sendResetCode(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        // delete old reset codes for this user
        passwordResetCodeRepository.deleteByUser(user);

        String code = generateNumericCode(CODE_LEN);
        var prc = new PasswordResetCode();
        prc.setUser(user);
        prc.setHashedCode(hashPassword(code));
        prc.setExpiresAt(Instant.now().plus(RESET_CODE_TTL));
        prc.setUsed(false);
        passwordResetCodeRepository.save(prc);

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
        var rnd = new SecureRandom();
        int n = (int)Math.pow(10, len);
        return String.format("%0" + len + "d", rnd.nextInt(n));
    }

    private static void requireValidPassword(String password) {
        if (password == null || !PASSWORD_PATTERN.matcher(password).matches()) {
            throw new IllegalArgumentException(PASSWORD_POLICY_ERROR);
        }
    }

    @Transactional
    public void verifyResetCode(String email, String code) {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase();
        String normalizedCode  = code == null ? "" : code.trim();

        if (!normalizedCode.matches("\\d{6}")) {
            throw new IllegalArgumentException("Invalid code format");
        }

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        PasswordResetCode resetCode = passwordResetCodeRepository.findTopByUserOrderByCreatedAtDesc(user)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired code"));

        if (resetCode.isUsed() || resetCode.getExpiresAt().isBefore(Instant.now())
                || !matches(normalizedCode, resetCode.getHashedCode())) {
            throw new IllegalStateException("Invalid or expired code");
        }
    }

    @Transactional
    public void resetPassword(String email, String code, String newPassword) {
        String normalizedEmail = email == null ? "" : email.trim().toLowerCase();
        String normalizedCode = code == null ? "" : code.trim();

        if (!normalizedCode.matches("\\d{6}")) {
            throw new IllegalArgumentException("Invalid code format");
        }

        String normalizedPassword = newPassword == null ? "" : newPassword.trim();
        requireValidPassword(normalizedPassword);

        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        PasswordResetCode resetCode = passwordResetCodeRepository.findTopByUserOrderByCreatedAtDesc(user)
                .orElseThrow(() -> new IllegalArgumentException("Invalid or expired code"));

        if (resetCode.isUsed() || resetCode.getExpiresAt().isBefore(Instant.now())
                || !matches(normalizedCode, resetCode.getHashedCode())) {
            throw new IllegalStateException("Invalid or expired code");
        }

        user.setPassword(hashPassword(normalizedPassword));
        resetCode.setUsed(true);
    }

    @Transactional
    public void saveRefreshToken(String email, String refreshToken) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        user.setRefreshToken(refreshToken);
        userRepository.save(user);
    }

    public boolean isRefreshTokenValid(String email, String token) {
        return userRepository.findByEmail(email)
                .map(u -> token.equals(u.getRefreshToken()))
                .orElse(false);
    }

    @Transactional
    public void invalidateRefreshToken(String email) {
        userRepository.findByEmail(email).ifPresent(u -> {
            u.setRefreshToken(null);
            userRepository.save(u);
        });
    }
}
