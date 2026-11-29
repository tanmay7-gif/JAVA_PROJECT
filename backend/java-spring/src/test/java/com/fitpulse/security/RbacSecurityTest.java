package com.fitpulse.security;

import com.fitpulse.config.SecurityConfig;
import com.fitpulse.security.CustomAccessDeniedHandler;
import com.fitpulse.security.JwtAuthenticationEntryPoint;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

public class RbacSecurityTest {

    @Test
    @DisplayName("JwtAuthenticationEntryPoint should return HTTP 401 Unauthorized with structured JSON")
    void testAuthenticationEntryPoint_Returns401() throws Exception {
        JwtAuthenticationEntryPoint entryPoint = new JwtAuthenticationEntryPoint();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/admin/dashboard");
        MockHttpServletResponse response = new MockHttpServletResponse();

        entryPoint.commence(request, response, new BadCredentialsException("Invalid token signature"));

        assertEquals(401, response.getStatus());
        assertEquals("application/json", response.getContentType());
        String body = response.getContentAsString();
        assertTrue(body.contains("\"status\":401"));
        assertTrue(body.contains("\"error\":\"Unauthorized\""));
        assertTrue(body.contains("\"success\":false"));
        assertTrue(body.contains("/api/v1/admin/dashboard"));
    }

    @Test
    @DisplayName("CustomAccessDeniedHandler should return HTTP 403 Forbidden with structured JSON")
    void testAccessDeniedHandler_Returns403() throws Exception {
        CustomAccessDeniedHandler handler = new CustomAccessDeniedHandler();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/admin/users");
        MockHttpServletResponse response = new MockHttpServletResponse();

        handler.handle(request, response, new AccessDeniedException("Access Denied"));

        assertEquals(403, response.getStatus());
        assertEquals("application/json", response.getContentType());
        String body = response.getContentAsString();
        assertTrue(body.contains("\"status\":403"));
        assertTrue(body.contains("\"error\":\"Forbidden\""));
        assertTrue(body.contains("\"success\":false"));
        assertTrue(body.contains("ROLE_ADMIN"));
        assertTrue(body.contains("/api/v1/admin/users"));
    }

    @Test
    @DisplayName("SecurityConfig should reject wildcard CORS origins when credentials are enabled")
    void testCorsConfiguration_RejectsWildcardOrigins() {
        JwtAuthenticationFilter filter = mock(JwtAuthenticationFilter.class);
        JwtAuthenticationEntryPoint entryPoint = new JwtAuthenticationEntryPoint();
        CustomAccessDeniedHandler deniedHandler = new CustomAccessDeniedHandler();

        assertThrows(IllegalStateException.class,
                () -> new SecurityConfig(filter, entryPoint, deniedHandler, "*"));
        assertThrows(IllegalStateException.class,
                () -> new SecurityConfig(filter, entryPoint, deniedHandler,
                        "http://localhost:5173,https://*.example.com"));
        assertThrows(IllegalStateException.class,
                () -> new SecurityConfig(filter, entryPoint, deniedHandler, "   "));
    }

    @Test
    @DisplayName("SecurityConfig corsConfigurationSource should whitelist only explicit trusted origins")
    void testCorsConfiguration_AllowsOnlyExplicitOrigins() {
        JwtAuthenticationFilter filter = mock(JwtAuthenticationFilter.class);
        SecurityConfig config = new SecurityConfig(
                filter,
                new JwtAuthenticationEntryPoint(),
                new CustomAccessDeniedHandler(),
                "http://localhost:5173, http://localhost:3000");

        CorsConfigurationSource source = config.corsConfigurationSource();
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/workouts");
        CorsConfiguration cors = source.getCorsConfiguration(req);

        assertNotNull(cors);
        assertEquals(Boolean.TRUE, cors.getAllowCredentials());
        assertNull(cors.getAllowedOriginPatterns());
        assertNotNull(cors.getAllowedOrigins());
        assertEquals(2, cors.getAllowedOrigins().size());
        assertTrue(cors.getAllowedOrigins().contains("http://localhost:5173"));
        assertTrue(cors.getAllowedOrigins().contains("http://localhost:3000"));
        assertFalse(cors.getAllowedOrigins().contains("*"));
    }
}
