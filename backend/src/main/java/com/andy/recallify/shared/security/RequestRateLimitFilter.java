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
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

public class RequestRateLimitFilter extends OncePerRequestFilter {
    private static final Map<String, Integer> IP_LIMITS = Map.of(
            "login", 10, "register", 5, "google", 10, "reset-send", 5, "reset-verify", 10, "generation", 5);
    private static final int GENERATION_ACCOUNT_LIMIT = 10;

    // One filter per API instance. All synchronous generation and PDF routes share these slots.
    // Fair, so waiting requests are served in arrival order.
    private final Semaphore generationSlots = new Semaphore(2, true);
    // Accounts with a generation waiting or running: one each, so nobody can hold every slot.
    private final Set<Long> activeAccounts = ConcurrentHashMap.newKeySet();
    // How long a request waits for a slot before 503. Tests shorten it.
    long slotWaitMillis = 20_000;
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
        Long account = bucket.equals("generation") ? authenticatedAccount() : null;
        if (retryAfter == 0 && account != null) {
            retryAfter = rateLimiter.hit("generation-account:" + account, GENERATION_ACCOUNT_LIMIT);
        }
        if (retryAfter > 0) {
            response.setHeader("Retry-After", Long.toString(retryAfter));
            reject(response, HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Please try again later.");
            return;
        }
        // Without an account a generation request goes straight on to its 401 and never takes a slot.
        if (account == null) {
            chain.doFilter(request, response);
            return;
        }

        // Wait or reject before multipart parsing, PDF extraction and the monthly quota update.
        if (!activeAccounts.add(account)) {
            reject(response, HttpStatus.CONFLICT, "You already have a generation in progress.");
            return;
        }
        try {
            if (!acquireSlot()) {
                response.setHeader("Retry-After", "5");
                reject(response, HttpStatus.SERVICE_UNAVAILABLE, "Generation is busy. Please try again shortly.");
                return;
            }
            try {
                chain.doFilter(request, response);
            } finally {
                generationSlots.release();
            }
        } finally {
            activeAccounts.remove(account);
        }
    }

    private boolean acquireSlot() {
        try {
            return generationSlots.tryAcquire(slotWaitMillis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static Long authenticatedAccount() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof Long account ? account : null;
    }

    private void reject(HttpServletResponse response, HttpStatus status, String detail) throws IOException {
        response.setStatus(status.value());
        response.setContentType("application/problem+json");
        objectMapper.writeValue(response.getOutputStream(), ProblemDetail.forStatusAndDetail(status, detail));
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
