package com.andy.recallify.shared.security;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GenerationConcurrencyTest {
    private final RequestRateLimitFilter filter =
            new RequestRateLimitFilter(new JsonMapper(), new RequestRateLimiter());

    @Test
    void concurrentPdfRequestsBlockFurtherWorkAcrossRoutesAndClients() throws Exception {
        filter.slotWaitMillis = 50;
        var started = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        FilterChain hold = (req, res) -> {
            started.countDown();
            try {
                assertThat(release.await(10, TimeUnit.SECONDS)).isTrue();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException(e);
            }
        };

        try (var pool = Executors.newFixedThreadPool(2)) {
            var quiz = pool.submit(() -> post("/api/mcq/generate-from-pdf", 1, hold));
            var cards = pool.submit(() -> post("/api/flashcard/generate-from-pdf", 2, hold));
            try {
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                for (String path : new String[]{"/ai/generateMcqs", "/ai/generateFlashcards",
                        "/api/upload/pdf", "/api/mcq/generate-from-pdf", "/api/flashcard/generate-from-pdf"}) {
                    var response = post(path, 3, (req, res) -> {
                        throw new AssertionError("Busy requests must not reach PDF parsing or quota accounting");
                    });
                    assertThat(response.getStatus()).isEqualTo(503);
                    assertThat(response.getHeader("Retry-After")).isEqualTo("5");
                    assertThat(response.getContentAsString()).contains("Generation is busy");
                }
                assertThat(post("/api/mcq/generate-from-pdf", 1, (req, res) -> {
                    throw new AssertionError("A second request from one account must not run");
                }).getStatus()).isEqualTo(409);
                assertThat(post("/api/user/login", 4, (req, res) -> {}).getStatus()).isEqualTo(200);
            } finally {
                release.countDown();
            }
            assertThat(quiz.get().getStatus()).isEqualTo(200);
            assertThat(cards.get().getStatus()).isEqualTo(200);
        }
        assertThat(post("/ai/generateMcqs", 5, (req, res) -> {}).getStatus()).isEqualTo(200);
    }

    @Test
    void waitingRequestRunsWhenASlotFrees() throws Exception {
        var started = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        FilterChain hold = (req, res) -> {
            started.countDown();
            try {
                release.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                throw new IOException(e);
            }
        };
        try (var pool = Executors.newFixedThreadPool(3)) {
            try {
                pool.submit(() -> post("/api/mcq/generate-from-pdf", 1, hold));
                pool.submit(() -> post("/api/mcq/generate-from-pdf", 2, hold));
                assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                var waiting = pool.submit(() -> post("/api/mcq/generate-from-pdf", 3, (req, res) -> {}));
                assertThatThrownBy(() -> waiting.get(200, TimeUnit.MILLISECONDS))
                        .isInstanceOf(java.util.concurrent.TimeoutException.class);
                release.countDown();
                assertThat(waiting.get(5, TimeUnit.SECONDS).getStatus()).isEqualTo(200);
            } finally {
                release.countDown();
            }
        }
    }

    @Test
    void exceptionsDoNotLeakSlots() {
        for (int i = 0; i < 3; i++) {
            assertThatThrownBy(() -> post("/api/mcq/generate-from-pdf", 6, (req, res) -> {
                throw new IOException("failed upload");
            })).isInstanceOf(IOException.class);
        }
    }

    private MockHttpServletResponse post(String path, int client, FilterChain chain) throws Exception {
        var request = new MockHttpServletRequest("POST", path);
        request.setRemoteAddr("192.0.2." + client);
        var response = new MockHttpServletResponse();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken((long) client, null, List.of()));
        try {
            filter.doFilter(request, response, chain);
        } finally {
            SecurityContextHolder.clearContext();
        }
        return response;
    }
}
