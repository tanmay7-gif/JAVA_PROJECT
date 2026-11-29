package com.fitpulse.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ServletSecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Unauthenticated requests to all servlet routes should return 401 Unauthorized")
    void unauthenticatedRequestsToServletsReturn401() throws Exception {
        mockMvc.perform(get("/servlet/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/servlet/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/servlets/admin/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/servlet/admin/dashboard")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/servlet/admin/users")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/servlet/workouts")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/servlet/workouts")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/servlets/workouts")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/servlet/goals")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/servlet/goals")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/servlets/goals")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/servlet/challenges")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/servlet/challenges")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/servlets/challenges")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/servlet/workouts")).andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/servlet/challenges/1")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "sarah@fitpulse.com", roles = "USER")
    @DisplayName("USER role should receive 403 Forbidden on admin and user-management servlet routes")
    void userRoleForbiddenOnAdminServletRoutes() throws Exception {
        mockMvc.perform(get("/servlet/users")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/servlet/users/1")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/servlets/users")).andExpect(status().isForbidden());
        mockMvc.perform(get("/servlet/admin/users")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/servlet/admin/users")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/servlets/admin/users")).andExpect(status().isForbidden());
        mockMvc.perform(post("/servlet/users")).andExpect(status().isForbidden());
        mockMvc.perform(put("/servlet/challenges/1")).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/servlet/challenges/1")).andExpect(status().isForbidden());
        mockMvc.perform(put("/api/v1/servlets/challenges/1")).andExpect(status().isForbidden());
        mockMvc.perform(delete("/servlet/challenges/1")).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/servlet/challenges/1")).andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/servlets/challenges/1")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "sarah@fitpulse.com", roles = "USER")
    @DisplayName("USER role should pass SecurityFilterChain for workout, goal, and challenge read/enroll routes")
    void userRoleAllowedThroughSecurityFilterOnAthleteServletRoutes() throws Exception {
        mockMvc.perform(get("/servlet/workouts")).andExpect(status().is(not(anyOf(is(401), is(403)))));
        mockMvc.perform(get("/api/servlet/workouts")).andExpect(status().is(not(anyOf(is(401), is(403)))));
        mockMvc.perform(get("/api/v1/servlets/workouts")).andExpect(status().is(not(anyOf(is(401), is(403)))));
        mockMvc.perform(get("/servlet/goals")).andExpect(status().is(not(anyOf(is(401), is(403)))));
        mockMvc.perform(get("/api/v1/servlets/goals")).andExpect(status().is(not(anyOf(is(401), is(403)))));
        mockMvc.perform(get("/servlet/challenges")).andExpect(status().is(not(anyOf(is(401), is(403)))));
        mockMvc.perform(post("/servlet/challenges/1/enroll")).andExpect(status().is(not(anyOf(is(401), is(403)))));
    }

    @Test
    @WithMockUser(username = "admin@fitpulse.com", roles = "ADMIN")
    @DisplayName("ADMIN role should pass SecurityFilterChain for admin and user-management servlet routes")
    void adminRoleAllowedThroughSecurityFilterOnAdminServletRoutes() throws Exception {
        mockMvc.perform(get("/servlet/users")).andExpect(status().is(not(anyOf(is(401), is(403)))));
        mockMvc.perform(get("/api/servlet/users")).andExpect(status().is(not(anyOf(is(401), is(403)))));
        mockMvc.perform(get("/api/v1/servlets/admin/users")).andExpect(status().is(not(anyOf(is(401), is(403)))));
        mockMvc.perform(put("/servlet/challenges/1")).andExpect(status().is(not(anyOf(is(401), is(403)))));
        mockMvc.perform(delete("/api/v1/servlets/challenges/1")).andExpect(status().is(not(anyOf(is(401), is(403)))));
    }

    @Test
    @DisplayName("Unauthenticated requests to /api/v1/auth/me should return 401 while /api/auth/login stays public")
    void authEndpointsProtection() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/login")).andExpect(status().is(not(anyOf(is(401), is(403)))));
        mockMvc.perform(post("/api/v1/auth/register")).andExpect(status().is(not(anyOf(is(401), is(403)))));
    }

    @Test
    @DisplayName("CORS preflight should allow trusted frontend origins and reject untrusted origins")
    void corsPreflightRestrictsOrigins() throws Exception {
        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));

        mockMvc.perform(options("/api/v1/auth/login")
                        .header("Origin", "https://evil-attacker.example.com")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
    }
}
