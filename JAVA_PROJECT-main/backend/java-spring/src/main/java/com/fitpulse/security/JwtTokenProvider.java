package com.fitpulse.security;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Date;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class JwtTokenProvider {

    static final String DEV_FALLBACK_SECRET =
            "C8n8DmeSZL1dwD2piI5S5skzJH9QLCl6TOoDrPSD5EXtYv028ZRH7mm4vSeF-oE6";

    private static final Set<String> DISALLOWED_SECRETS = Set.of(
            "fitpulse_super_secure_jwt_secret_key_2026_xyz!",
            "404E635266556A586E3272357538782F413F4428472B4B6250645367566B5970",
            "fitpulse_fallback_secret_key_2026",
            "replace_with_a_secure_256bit_plus_jwt_secret",
            "replace_with_a_secure_jwt_secret_in_production"
    );

    private static final int MIN_SECRET_BYTES = 32;

    private final SecretKey key;
    private final long jwtExpirationMs;
    private final String jwtIssuer;

    public JwtTokenProvider(String jwtSecret, long jwtExpirationMs) {
        this(jwtSecret, jwtExpirationMs, "fitpulse-enterprise-spring", null);
    }

    @Autowired
    public JwtTokenProvider(
            @Value("${app.jwt.secret}") String jwtSecret,
            @Value("${app.jwt.expiration-ms}") long jwtExpirationMs,
            @Value("${app.jwt.issuer:fitpulse-enterprise-spring}") String jwtIssuer,
            Environment environment) {

        validateSecret(jwtSecret, environment);
        byte[] keyBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        this.key = Keys.hmacShaKeyFor(keyBytes);
        this.jwtExpirationMs = jwtExpirationMs;
        this.jwtIssuer = jwtIssuer;
    }

    private void validateSecret(String jwtSecret, Environment environment) {
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException(
                    "JWT signing secret must be configured via JWT_SECRET or FITPULSE_JWT_SECRET.");
        }
        String trimmed = jwtSecret.trim();
        if (DISALLOWED_SECRETS.contains(trimmed)) {
            throw new IllegalStateException(
                    "Exposed or placeholder JWT signing secret is disallowed; rotate JWT_SECRET.");
        }
        if (isProductionProfile(environment) && DEV_FALLBACK_SECRET.equals(trimmed)) {
            throw new IllegalStateException(
                    "Development fallback JWT secret cannot be used in production profile; set JWT_SECRET.");
        }
        if (jwtSecret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "JWT signing secret must be at least 256 bits (32 bytes).");
        }
    }

    private boolean isProductionProfile(Environment environment) {
        if (environment == null) {
            return false;
        }
        return Arrays.stream(environment.getActiveProfiles())
                .anyMatch(profile -> "prod".equalsIgnoreCase(profile) || "production".equalsIgnoreCase(profile));
    }

    public String generateToken(Authentication authentication) {
        UserDetails userDetails = (UserDetails) authentication.getPrincipal();
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + jwtExpirationMs);

        String roles = userDetails.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.joining(","));

        JwtBuilder builder = Jwts.builder()
                .subject(userDetails.getUsername())
                .claim("roles", roles)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(key);

        if (jwtIssuer != null && !jwtIssuer.isBlank()) {
            builder.issuer(jwtIssuer);
        }

        return builder.compact();
    }

    public String getUsernameFromJwt(String token) {
        return buildParser().parseSignedClaims(token).getPayload().getSubject();
    }

    public boolean validateToken(String token) {
        try {
            buildParser().parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }

    private JwtParser buildParser() {
        JwtParserBuilder builder = Jwts.parser().verifyWith(key);
        if (jwtIssuer != null && !jwtIssuer.isBlank()) {
            builder.requireIssuer(jwtIssuer);
        }
        return builder.build();
    }
}
