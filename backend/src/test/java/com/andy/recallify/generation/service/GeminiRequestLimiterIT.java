package com.andy.recallify.generation.service;

import com.andy.recallify.PostgresIT;
import com.andy.recallify.generation.api.GeminiRequestLimitExceededException;
import com.andy.recallify.generation.api.GenerationDisabledException;
import com.andy.recallify.identity.api.IdentityUserLookup;
import com.andy.recallify.identity.model.User;
import com.andy.recallify.identity.repository.UserRepository;
import com.andy.recallify.identity.service.IdentityUserLookupService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({GeminiRequestLimiter.class, IdentityUserLookupService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class GeminiRequestLimiterIT extends PostgresIT {
    private static final int LIMIT = GeminiRequestLimiter.MONTHLY_LIMIT;

    @Autowired private GeminiRequestLimiter limiter;
    @Autowired private IdentityUserLookup users;
    @Autowired private UserRepository userRepository;

    // Nothing here rolls back, and the Postgres container is shared by every IT.
    @AfterEach
    void cleanUp() {
        userRepository.deleteAll();
    }

    private Long newUser(String email) {
        User user = new User();
        user.setEmail(email);
        user.setName("Test");
        user.setPassword("password");
        userRepository.save(user);
        return user.getId();
    }

    @Test
    void chargesOneUnitPerRequestAndStopsAtTheLimit() {
        Long email = newUser("serial@example.com");
        for (int i = 0; i < LIMIT; i++) limiter.recordRequest(email);

        assertThat(limiter.remaining(email)).isZero();
        assertThatThrownBy(() -> limiter.recordRequest(email)).isInstanceOf(GeminiRequestLimitExceededException.class);
        assertThat(limiter.remaining(newUser("other@example.com"))).isEqualTo(LIMIT);
    }

    @Test
    void killSwitchRejectsWithoutChargingAndResumesWhenReEnabled() {
        Long email = newUser("kill@example.com");
        ReflectionTestUtils.setField(limiter, "enabled", false);
        try {
            assertThatThrownBy(() -> limiter.recordRequest(email)).isInstanceOf(GenerationDisabledException.class);
            assertThat(limiter.remaining(email)).isEqualTo(LIMIT);
        } finally {
            ReflectionTestUtils.setField(limiter, "enabled", true);
        }
        limiter.recordRequest(email);
        assertThat(limiter.remaining(email)).isEqualTo(LIMIT - 1);
    }

    @Test
    void newMonthRestartsTheCount() {
        Long email = newUser("rollover@example.com");
        LocalDate lastMonth = LocalDate.now().withDayOfMonth(1).minusMonths(1);
        for (int i = 0; i < LIMIT; i++) assertThat(users.tryConsumeGeneration(email, lastMonth, LIMIT)).isTrue();
        assertThat(users.tryConsumeGeneration(email, lastMonth, LIMIT)).isFalse();

        limiter.recordRequest(email); // first request of a new month starts at 1
        assertThat(limiter.remaining(email)).isEqualTo(LIMIT - 1);
    }

    @Test
    void concurrentRequestsNeverExceedTheLimit() throws Exception {
        Long email = newUser("race@example.com");
        int attempts = LIMIT + 20;
        var pool = Executors.newFixedThreadPool(16);
        var allowed = new AtomicInteger();
        var rejected = new AtomicInteger();
        try {
            var tasks = IntStream.range(0, attempts).<Callable<Void>>mapToObj(i -> () -> {
                try {
                    limiter.recordRequest(email);
                    allowed.incrementAndGet();
                } catch (GeminiRequestLimitExceededException e) {
                    rejected.incrementAndGet();
                }
                return null;
            }).toList();
            for (var f : pool.invokeAll(tasks)) f.get(); // surfaces any non-limit failure
        } finally {
            pool.shutdownNow();
        }

        assertThat(allowed.get()).isEqualTo(LIMIT);
        assertThat(rejected.get()).isEqualTo(attempts - LIMIT);
        assertThat(limiter.remaining(email)).isZero();
    }
}
