
package com.careflow.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;

class JwtConfigurationTest {

    private JWTGenerator jwtGenerator;

    @BeforeEach
    void setUp() {
        jwtGenerator = new JWTGenerator();
        ReflectionTestUtils.setField(jwtGenerator, "jwtSecret", "ThisIsAVeryLongSecretKeyUsedOnlyForUnitTestingPurposes1234567890!");
        jwtGenerator.init();
    }

    @Test
    @DisplayName("Default JWT expiration is 86400000 ms (24 hours)")
    void defaultJwtExpirationIs24Hours() {
        assertThat(jwtGenerator.getJwtExpirationMs()).isEqualTo(86400000L);
        assertThat(jwtGenerator.getJwtExpirationMs()).isEqualTo(SecurityConstants.JWT_EXPIRATION);
    }

    @Test
    @DisplayName("JWT generated with default expiration has expiration timestamp ~24 hours from issuance")
    void defaultExpirationCalculatedCorrectly() {
        Authentication auth = new UsernamePasswordAuthenticationToken("testuser", "password", Collections.emptyList());
        long beforeTime = System.currentTimeMillis();
        String token = jwtGenerator.generateToken(auth);
        long afterTime = System.currentTimeMillis();

        Date expiration = jwtGenerator.getExpirationDateFromJWT(token);
        // JWT timestamps are stored in integer seconds per RFC 7519, so allow 1-second margin
        long expectedMin = (beforeTime + 86400000L) - 1000L;
        long expectedMax = (afterTime + 86400000L) + 1000L;

        assertThat(expiration.getTime()).isBetween(expectedMin, expectedMax);
        assertThat(jwtGenerator.validateToken(token)).isTrue();
        assertThat(jwtGenerator.getUsernameFromJWT(token)).isEqualTo("testuser");
    }

    @Test
    @DisplayName("Custom configured JWT expiration via setJwtExpirationMs is respected in token generation")
    void customJwtExpirationIsRespected() {
        long customExpirationMs = 3600000L; // 1 hour
        jwtGenerator.setJwtExpirationMs(customExpirationMs);

        Authentication auth = new UsernamePasswordAuthenticationToken("customuser", "password", Collections.emptyList());
        long beforeTime = System.currentTimeMillis();
        String token = jwtGenerator.generateToken(auth);
        long afterTime = System.currentTimeMillis();

        Date expiration = jwtGenerator.getExpirationDateFromJWT(token);
        // JWT timestamps are stored in integer seconds per RFC 7519, so allow 1-second margin
        long expectedMin = (beforeTime + customExpirationMs) - 1000L;
        long expectedMax = (afterTime + customExpirationMs) + 1000L;

        assertThat(expiration.getTime()).isBetween(expectedMin, expectedMax);
        assertThat(jwtGenerator.validateToken(token)).isTrue();
    }

    @Test
    @DisplayName("Expired JWT token fails validation")
    void expiredTokenFailsValidation() throws InterruptedException {
        // Set a very short expiration of 50 ms
        jwtGenerator.setJwtExpirationMs(50L);

        Authentication auth = new UsernamePasswordAuthenticationToken("expiringuser", "password", Collections.emptyList());
        String token = jwtGenerator.generateToken(auth);

        // Sleep to let it expire
        Thread.sleep(100L);

        assertThat(jwtGenerator.validateToken(token)).isFalse();
    }
}
