package com.andy.recallify.shared.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

class JwtUtilTest {
    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "jwtSecretKey", "01234567890123456789012345678901");
    }

    @Test
    void accessAndRefreshTokensCannotBeUsedInterchangeably() {
        String accessToken = jwtUtil.generateAccessToken("user@example.com", 4);
        String refreshToken = jwtUtil.generateRefreshToken("user@example.com");

        assertThat(jwtUtil.isAccessToken(accessToken)).isTrue();
        assertThat(jwtUtil.isRefreshToken(accessToken)).isFalse();
        assertThat(jwtUtil.extractSessionVersion(accessToken)).isEqualTo(4L);
        assertThat(jwtUtil.isRefreshToken(refreshToken)).isTrue();
        assertThat(jwtUtil.isAccessToken(refreshToken)).isFalse();
    }

    @Test
    void invalidTokensAreRejectedAsBothTypes() {
        assertThat(jwtUtil.isAccessToken("invalid")).isFalse();
        assertThat(jwtUtil.isRefreshToken("invalid")).isFalse();
    }
}
