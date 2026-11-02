package com.andy.recallify.identity.controller;

import com.andy.recallify.identity.service.UserService;
import com.andy.recallify.identity.dto.LoginRequest;
import com.andy.recallify.identity.dto.RegisterRequest;
import com.andy.recallify.identity.dto.ResetPasswordRequest;
import com.andy.recallify.identity.dto.UpdateUserRequest;
import com.andy.recallify.identity.dto.VerifyResetCodeRequest;
import com.andy.recallify.identity.model.User;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import com.andy.recallify.shared.security.JwtUtil;
import com.andy.recallify.shared.security.RequestRateLimiter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping(path = "api/user")
public class UserController {
    private static final Logger log = LoggerFactory.getLogger(UserController.class);

    private final UserService userService;

    private final JwtUtil jwtUtil;
    private final JwtDecoder googleJwtDecoder;
    private final RequestRateLimiter rateLimiter;

    @Value("${GOOGLE_CLIENT_ID:}")
    private String googleClientId;

    @Autowired
    public UserController(UserService userService, JwtUtil jwtUtil, JwtDecoder googleJwtDecoder, RequestRateLimiter rateLimiter) {
        this.userService = userService;
        this.jwtUtil = jwtUtil;
        this.googleJwtDecoder = googleJwtDecoder;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/register")
    public ResponseEntity<?> addNewUser(@RequestBody RegisterRequest request) {
        try {
            User user = new User();
            user.setName(request.name());
            user.setEmail(request.email());
            user.setPassword(request.password());
            User registered = userService.addNewUser(user);
            String accessToken = jwtUtil.generateAccessToken(registered.getEmail(), registered.getSessionVersion());
            String refreshToken = jwtUtil.generateRefreshToken(registered.getEmail());
            userService.saveRefreshToken(registered.getEmail(), refreshToken);

            return ResponseEntity.ok().body(Map.of(
                    "accessToken", accessToken,
                    "refreshToken", refreshToken,
                    "name", registered.getName(),
                    "email", registered.getEmail()
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
                    Map.of("error", e.getMessage())
            );
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request) {
        String account = request.getEmail() == null ? "unknown" : request.getEmail().trim().toLowerCase(Locale.ROOT);
        long retryAfter = rateLimiter.hit("login-account:" + account, 10);
        if (retryAfter > 0) return rateLimited(retryAfter);
        try {
            User user = userService.login(request.getEmail(), request.getPassword());

            String accessToken = jwtUtil.generateAccessToken(user.getEmail(), user.getSessionVersion());
            String refreshToken = jwtUtil.generateRefreshToken(user.getEmail());
            userService.saveRefreshToken(user.getEmail(), refreshToken);

            return ResponseEntity.ok().body(Map.of(
                    "accessToken", accessToken,
                    "refreshToken", refreshToken,
                    "name", user.getName(),
                    "email", user.getEmail()
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
                    Map.of("error", e.getMessage())
            );
        }
    }

    private ResponseEntity<?> rateLimited(long retryAfter) {
        return ResponseEntity.status(429).header("Retry-After", Long.toString(retryAfter))
                .body(Map.of("error", "Too many requests. Please try again later."));
    }

    @PostMapping("/google")
    public ResponseEntity<?> loginWithGoogle(@RequestBody Map<String, String> request) {
        try {
            if (googleClientId == null || googleClientId.isBlank()) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "Google sign-in is not configured"));
            }
            String credential = request.get("credential");
            if (credential == null || credential.isBlank()) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid Google credential"));
            }
            Jwt googleToken = googleJwtDecoder.decode(credential);
            String issuer = googleToken.getIssuer().toString();
            String googleEmail = googleToken.getClaimAsString("email");
            String hostedDomain = googleToken.getClaimAsString("hd");
            if (!googleToken.getAudience().contains(googleClientId)
                    || !("https://accounts.google.com".equals(issuer) || "accounts.google.com".equals(issuer))
                    || !Boolean.TRUE.equals(googleToken.getClaim("email_verified"))
                    || googleEmail == null
                    || !(googleEmail.toLowerCase().endsWith("@gmail.com") || hostedDomain != null)) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid Google credential"));
            }
            User user = userService.loginWithGoogle(googleEmail, googleToken.getClaimAsString("name"));
            String accessToken = jwtUtil.generateAccessToken(user.getEmail(), user.getSessionVersion());
            String refreshToken = jwtUtil.generateRefreshToken(user.getEmail());
            userService.saveRefreshToken(user.getEmail(), refreshToken);
            return ResponseEntity.ok(Map.of("accessToken", accessToken, "refreshToken", refreshToken,
                    "name", user.getName(), "email", user.getEmail()));
        } catch (BadJwtException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid Google credential"));
        } catch (JwtException e) { // e.g. Google's key endpoint unreachable
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "Google sign-in is temporarily unavailable"));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", "Google sign-in failed"));
        }
    }


    @PutMapping("/edit")
    public ResponseEntity<?> updateUser(
            @RequestBody UpdateUserRequest updateUserRequest,
            @AuthenticationPrincipal String email
    ) {
        try {
            User updatedUser = userService.updateUser(email, updateUserRequest);

            String updatedAccessToken = jwtUtil.generateAccessToken(updatedUser.getEmail(), updatedUser.getSessionVersion());
            String updatedRefreshToken = jwtUtil.generateRefreshToken(updatedUser.getEmail());
            userService.saveRefreshToken(updatedUser.getEmail(), updatedRefreshToken);

            return ResponseEntity.ok(Map.of(
                    "accessToken", updatedAccessToken,
                    "refreshToken", updatedRefreshToken,
                    "name", updatedUser.getName(),
                    "email", updatedUser.getEmail()
            ));
        } catch (Exception e) {
            return ResponseEntity
                    .status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/sendResetCode")
    public ResponseEntity<?> sendResetCode(@RequestBody String email, HttpServletRequest request) {
        try {
            userService.sendResetCode(email, request.getRemoteAddr());
        } catch (Exception e) {
            // Keep account existence and mail delivery status private.
            log.warn("Password reset request could not be completed", e);
        }
        return ResponseEntity.ok(Map.of("success", "If an account exists, a reset code has been sent."));
    }

    @PostMapping("/verifyResetCode")
    public ResponseEntity<?> verifyResetCode(@RequestBody VerifyResetCodeRequest verifyResetCodeRequest, HttpServletRequest request) {
        try {
            if (userService.verifyResetCode(verifyResetCodeRequest.email(), verifyResetCodeRequest.code(), request.getRemoteAddr())) {
                return ResponseEntity.ok().build();
            }
        } catch (Exception e) {
            // Use the same response for unknown accounts, wrong codes and rate limits.
            log.error("Password reset code verification failed", e);
        }
        return invalidResetCode();
    }

    @PutMapping("/resetPassword")
    public ResponseEntity<?> resetPassword(
            @RequestBody ResetPasswordRequest resetPasswordRequest, HttpServletRequest request) {
        try {
            if (userService.resetPassword(
                    resetPasswordRequest.email(),
                    resetPasswordRequest.code(),
                    resetPasswordRequest.newPassword(), request.getRemoteAddr())) {
                return ResponseEntity.ok().build();
            }
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        } catch (Exception e) {
            // Do not reveal whether the account or code exists.
            log.error("Password reset failed", e);
        }
        return invalidResetCode();
    }

    private ResponseEntity<?> invalidResetCode() {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", "Invalid or expired code"));
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refreshToken(@RequestBody Map<String, String> payload) {
        try {
            String refreshToken = payload.get("refreshToken");
            if (!jwtUtil.isRefreshToken(refreshToken)) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid refresh token"));
            }
            String email = jwtUtil.extractEmail(refreshToken);

            Long sessionVersion = userService.sessionVersionForRefreshToken(email, refreshToken);
            if (sessionVersion == null) {
                return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Invalid refresh token"));
            }

            String newAccessToken = jwtUtil.generateAccessToken(email, sessionVersion);
            return ResponseEntity.ok(Map.of("accessToken", newAccessToken));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", "Token refresh failed"));
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@AuthenticationPrincipal String email) {
        try {
            userService.invalidateRefreshToken(email);

            return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
        }
    }
}
