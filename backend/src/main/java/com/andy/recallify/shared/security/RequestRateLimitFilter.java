package com.andy.recallify.shared.security;

import tools.jackson.databind.json.JsonMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.Semaphore;

public class RequestRateLimitFilter extends OncePerRequestFilter {
    private static final Map<String, Integer> IP_LIMITS = Map.of(
            "login", 10, "register", 5, "google", 10, "reset-send", 5, "reset-verify", 10, "generation", 5);
    private static final int GENERATION_ACCOUNT_LIMIT = 10;

    // One filter per API instance. All synchronous generation and PDF routes share these slots.
    private final Semaphore generationSlots = new Semaphore(2);
    private final JsonMapper objectMapper;
    private final RequestRateLimiter rateLimiter;

    public RequestRateLimitFilter(JsonMapper objectMapper, RequestRateLimiter rateLimiter) {
        this.objectMapper = objectMapper;
        this.rateLimiter = rateLimiter;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String bucket = bucketFor(request);
        if (bucket == null) {
            chain.doFilter(request, response);
            return;
        }

        long retryAfter = rateLimiter.hit(bucket + "-ip:" + request.getRemoteAddr(), IP_LIMITS.get(bucket));
        if (retryAfter == 0 && bucket.equals("generation")) {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication != null && authentication.isAuthenticated()
                    && authentication.getPrincipal() instanceof Long account) {
                retryAfter = rateLimiter.hit("generation-account:" + account, GENERATION_ACCOUNT_LIMIT);
            }
        }
        if (retryAfter > 0) {
            response.setStatus(429);
            response.setContentType("application/problem+json");
            response.setHeader("Retry-After", Long.toString(retryAfter));
            objectMapper.writeValue(response.getOutputStream(), ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Please try again later."));
            return;
        }
        if (!bucket.equals("generation")) {
            chain.doFilter(request, response);
            return;
        }

        // Reject before multipart parsing, PDF extraction and the monthly quota update.
        if (!generationSlots.tryAcquire()) {
            response.setStatus(503);
            response.setContentType("application/problem+json");
            response.setHeader("Retry-After", "5");
            objectMapper.writeValue(response.getOutputStream(), ProblemDetail.forStatusAndDetail(
                    HttpStatus.SERVICE_UNAVAILABLE, "Generation is busy. Please try again shortly."));
            return;
        }
        try {
            chain.doFilter(request, response);
        } finally {
            generationSlots.release();
        }
    }

    // Match the decoded path Spring MVC routes on, so encoded variants of a route can't skip the limit.
    private static String bucketFor(HttpServletRequest request) {
        String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
        return switch (request.getMethod().toUpperCase()) {
            case "POST" -> switch (path) {
                case "/api/user/login" -> "login";
                case "/api/user/register" -> "register";
                case "/api/user/google" -> "google";
                case "/api/user/sendResetCode" -> "reset-send";
                case "/api/user/verifyResetCode" -> "reset-verify";
                case "/ai/generateMcqs", "/ai/generateFlashcards", "/api/upload/pdf",
                     "/api/mcq/generate-from-pdf", "/api/flashcard/generate-from-pdf" -> "generation";
                default -> null;
            };
            case "PUT" -> path.equals("/api/user/resetPassword") ? "reset-verify" : null;
            default -> null;
        };
    }
}
