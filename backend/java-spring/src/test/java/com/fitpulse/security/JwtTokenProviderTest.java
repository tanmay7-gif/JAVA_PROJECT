package com.fitpulse.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

public class JwtTokenProviderTest {

    private JwtTokenProvider tokenProvider;
    private final String secret = "test-rotated-signing-secret-with-at-least-256-bits-of-entropy-2026";
    private final long expirationMs = 3600000; // 1 hour

    @BeforeEach
    void setUp() {
        tokenProvider = new JwtTokenProvider(secret, expirationMs);
    }

    @Test
    @DisplayName("Should generate and validate JWT token and extract subject")
    void testGenerateAndValidateToken_Success() {
        UserDetails userDetails = new User(
                "sarah@fitpulse.com",
                "password",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))
        );
        Authentication auth = new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());

        String token = tokenProvider.generateToken(auth);
        assertNotNull(token);
        assertTrue(token.length() > 20);

        assertTrue(tokenProvider.validateToken(token));
        assertEquals("sarah@fitpulse.com", tokenProvider.getUsernameFromJwt(token));
    }

    @Test
    @DisplayName("Should reject malformed or invalid JWT signature")
    void testValidateToken_InvalidToken() {
        assertFalse(tokenProvider.validateToken("invalid.token.signature"));
    }

    @Test
    @DisplayName("Should reject blank or short (< 32 bytes) JWT secret")
    void testConstructor_RejectsWeakOrBlankSecret() {
        assertThrows(IllegalStateException.class, () -> new JwtTokenProvider("", expirationMs));
        assertThrows(IllegalStateException.class, () -> new JwtTokenProvider("too-short-secret", expirationMs));
    }

    @Test
    @DisplayName("Should reject exposed legacy or placeholder JWT secrets")
    void testConstructor_RejectsExposedLegacySecrets() {
        assertThrows(IllegalStateException.class,
                () -> new JwtTokenProvider("fitpulse_super_secure_jwt_secret_key_2026_xyz!", expirationMs));
        assertThrows(IllegalStateException.class,
                () -> new JwtTokenProvider("404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970", expirationMs));
    }

    @Test
    @DisplayName("Should reject development fallback secret when prod profile is active")
    void testConstructor_RejectsDevFallbackInProdProfile() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");

        assertThrows(IllegalStateException.class, () -> new JwtTokenProvider(
                JwtTokenProvider.DEV_FALLBACK_SECRET,
                expirationMs,
                "fitpulse-enterprise-spring",
                prodEnv
        ));

        JwtTokenProvider validProdProvider = new JwtTokenProvider(
                secret,
                expirationMs,
                "fitpulse-enterprise-spring",
                prodEnv
        );
        assertNotNull(validProdProvider);
    }
}
