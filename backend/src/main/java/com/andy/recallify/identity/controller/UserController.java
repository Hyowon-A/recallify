package com.andy.recallify.identity.controller;

import com.andy.recallify.identity.dto.LoginRequest;
import com.andy.recallify.identity.dto.RegisterRequest;
import com.andy.recallify.identity.dto.ResetPasswordRequest;
import com.andy.recallify.identity.dto.UpdateUserRequest;
import com.andy.recallify.identity.dto.VerifyResetCodeRequest;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.service.UserService;
import com.andy.recallify.shared.security.JwtUtil;
import com.andy.recallify.shared.security.RequestRateLimiter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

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
    public Map<String, String> addNewUser(@Valid @RequestBody RegisterRequest request) {
        User user = new User();
        user.setName(request.name());
        user.setEmail(request.email());
        user.setPassword(request.password());
        return session(userService.addNewUser(user));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest request) {
        String account = request.getEmail() == null ? "unknown" : request.getEmail().trim().toLowerCase(Locale.ROOT);
        long retryAfter = rateLimiter.hit("login-account:" + account, 10);
        if (retryAfter > 0) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).header("Retry-After", Long.toString(retryAfter))
                    .body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Please try again later."));
        }
        return ResponseEntity.ok(session(userService.login(request.getEmail(), request.getPassword())));
    }

    @PostMapping("/google")
    public Map<String, String> loginWithGoogle(@RequestBody Map<String, String> request) {
        if (googleClientId == null || googleClientId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not configured");
        }
        String credential = request.get("credential");
        if (credential == null || credential.isBlank()) throw invalidGoogleCredential();
        Jwt googleToken;
        try {
            googleToken = googleJwtDecoder.decode(credential);
        } catch (BadJwtException e) {
            throw invalidGoogleCredential();
        } catch (JwtException e) { // e.g. Google's key endpoint unreachable
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is temporarily unavailable");
        }
        String issuer = googleToken.getIssuer().toString();
        String googleEmail = googleToken.getClaimAsString("email");
        String hostedDomain = googleToken.getClaimAsString("hd");
        if (!googleToken.getAudience().contains(googleClientId)
                || !("https://accounts.google.com".equals(issuer) || "accounts.google.com".equals(issuer))
                || !Boolean.TRUE.equals(googleToken.getClaim("email_verified"))
                || googleEmail == null
                || !(googleEmail.toLowerCase().endsWith("@gmail.com") || hostedDomain != null)) {
            throw invalidGoogleCredential();
        }
        return session(userService.loginWithGoogle(googleEmail, googleToken.getClaimAsString("name")));
    }

    private static ResponseStatusException invalidGoogleCredential() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Google credential");
    }

    @PutMapping("/edit")
    public Map<String, String> updateUser(@RequestBody UpdateUserRequest request, @AuthenticationPrincipal Long userId) {
        return session(userService.updateUser(userId, request));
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
        throw invalidResetCode();
    }

    @PutMapping("/resetPassword")
    public ResponseEntity<?> resetPassword(@RequestBody ResetPasswordRequest body, HttpServletRequest request) {
        try {
            if (userService.resetPassword(body.email(), body.code(), body.newPassword(), request.getRemoteAddr())) {
                return ResponseEntity.ok().build();
            }
        } catch (IllegalArgumentException e) {
            throw e; // password policy message
        } catch (Exception e) {
            // Do not reveal whether the account or code exists.
            log.error("Password reset failed", e);
        }
        throw invalidResetCode();
    }

    private static ResponseStatusException invalidResetCode() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid or expired code");
    }

    @PostMapping("/refresh")
    public Map<String, String> refreshToken(@RequestBody Map<String, String> payload) {
        try {
            String refreshToken = payload.get("refreshToken");
            if (jwtUtil.isRefreshToken(refreshToken)) {
                Long userId = jwtUtil.extractUserId(refreshToken);
                Long sessionVersion = userService.sessionVersionForRefreshToken(userId, refreshToken);
                if (sessionVersion != null) {
                    return Map.of("accessToken", jwtUtil.generateAccessToken(userId, sessionVersion));
                }
            }
        } catch (RuntimeException e) {
            log.debug("Token refresh failed", e);
        }
        throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid refresh token");
    }

    @PostMapping("/logout")
    public Map<String, String> logout(@AuthenticationPrincipal Long userId) {
        userService.invalidateRefreshToken(userId);
        return Map.of("message", "Logged out successfully");
    }

    @DeleteMapping("/me")
    public ResponseEntity<Void> deleteAccount(@AuthenticationPrincipal Long userId) {
        userService.deleteUser(userId);
        return ResponseEntity.noContent().build();
    }

    /** Issues a fresh access and refresh token pair and stores the refresh token. */
    private Map<String, String> session(User user) {
        String refreshToken = jwtUtil.generateRefreshToken(user.getId());
        userService.saveRefreshToken(user.getId(), refreshToken);
        return Map.of(
                "accessToken", jwtUtil.generateAccessToken(user.getId(), user.getSessionVersion()),
                "refreshToken", refreshToken,
                "name", user.getName(),
                "email", user.getEmail());
    }
}
