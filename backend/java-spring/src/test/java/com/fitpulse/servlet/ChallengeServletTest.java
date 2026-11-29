package com.fitpulse.servlet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitpulse.model.FitnessChallenge;
import com.fitpulse.model.User;
import com.fitpulse.model.enums.Role;
import com.fitpulse.model.enums.TargetMetric;
import com.fitpulse.service.jdbc.IChallengeJdbcService;
import com.fitpulse.service.jdbc.IUserJdbcService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class ChallengeServletTest {

    @Mock
    private IChallengeJdbcService challengeJdbcService;

    @Mock
    private IUserJdbcService userJdbcService;

    private ChallengeServlet challengeServlet;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private User athleteUser;
    private User adminUser;

    @BeforeEach
    void setUp() throws Exception {
        challengeServlet = new ChallengeServlet(challengeJdbcService, userJdbcService);
        athleteUser = new User("Athlete", "athlete@fitpulse.com", "hash", Role.USER, null);
        athleteUser.setId(5L);

        adminUser = new User("Admin", "admin@fitpulse.com", "hash", Role.ADMIN, null);
        adminUser.setId(99L);

        authenticateAs(athleteUser);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void authenticateAs(User user) throws Exception {
        String authority = "ROLE_" + user.getRole().name();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        user.getEmail(),
                        null,
                        List.of(new SimpleGrantedAuthority(authority))
                )
        );
        lenient().when(userJdbcService.getUserByEmail(user.getEmail())).thenReturn(Optional.of(user));
    }

    @Test
    @DisplayName("GET /servlet/challenges should return 200 OK and list of all challenges")
    void testDoGet_AllChallenges() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setPathInfo("/");
        MockHttpServletResponse response = new MockHttpServletResponse();

        FitnessChallenge c = new FitnessChallenge("Spring Sprint", "Burn 5000 kcal", TargetMetric.CALORIES,
                5000, LocalDateTime.now(), LocalDateTime.now().plusDays(30), null, "SPRINTER", 300);
        c.setId(1L);

        when(challengeJdbcService.getAllChallenges()).thenReturn(List.of(c));

        challengeServlet.doGet(request, response);

        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("All challenges retrieved via JDBC"));
        assertTrue(response.getContentAsString().contains("Spring Sprint"));
    }

    @Test
    @DisplayName("GET /servlet/challenges/active should return active challenges")
    void testDoGet_ActiveChallenges() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setPathInfo("/active");
        MockHttpServletResponse response = new MockHttpServletResponse();

        FitnessChallenge c = new FitnessChallenge("Active Challenge", "Active desc", TargetMetric.WORKOUT_COUNT,
                10, LocalDateTime.now(), LocalDateTime.now().plusDays(10), null, "ACTIVE", 200);
        c.setId(2L);

        when(challengeJdbcService.getActiveChallenges()).thenReturn(List.of(c));

        challengeServlet.doGet(request, response);

        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("Active challenges retrieved via JDBC"));
        assertTrue(response.getContentAsString().contains("Active Challenge"));
    }

    @Test
    @DisplayName("POST /servlet/challenges as ADMIN should create a new challenge")
    void testDoPost_CreateChallenge() throws Exception {
        authenticateAs(adminUser);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        Map<String, Object> body = Map.of(
                "title", "Iron Titan",
                "description", "Burn 10,000 kcal",
                "targetMetric", "CALORIES",
                "targetValue", 10000,
                "rewardXp", 500
        );
        request.setContent(objectMapper.writeValueAsBytes(body));
        MockHttpServletResponse response = new MockHttpServletResponse();

        FitnessChallenge created = new FitnessChallenge("Iron Titan", "Burn 10,000 kcal",
                TargetMetric.CALORIES, 10000, LocalDateTime.now(), LocalDateTime.now().plusDays(30),
                null, "CHALLENGER", 500);
        created.setId(3L);

        when(challengeJdbcService.createChallenge(any(FitnessChallenge.class))).thenReturn(created);

        challengeServlet.doPost(request, response);

        assertEquals(201, response.getStatus());
        assertTrue(response.getContentAsString().contains("Challenge successfully created via JDBC"));
        assertTrue(response.getContentAsString().contains("Iron Titan"));
    }

    @Test
    @DisplayName("POST /servlet/challenges as USER should return 403 Forbidden")
    void testDoPost_CreateChallenge_NonAdmin_Returns403() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        Map<String, Object> body = Map.of(
                "title", "Unauthorized Challenge",
                "targetMetric", "CALORIES",
                "targetValue", 1000
        );
        request.setContent(objectMapper.writeValueAsBytes(body));
        MockHttpServletResponse response = new MockHttpServletResponse();

        challengeServlet.doPost(request, response);

        assertEquals(403, response.getStatus());
        verify(challengeJdbcService, never()).createChallenge(any());
    }

    @Test
    @DisplayName("POST /servlet/challenges/1/enroll should enroll authenticated athlete via atomic transaction")
    void testDoPost_EnrollAthlete() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setPathInfo("/1/enroll");
        Map<String, Object> body = Map.of("userId", 5);
        request.setContent(objectMapper.writeValueAsBytes(body));
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(challengeJdbcService.enrollAthleteInChallenge(5L, 1L)).thenReturn(true);

        challengeServlet.doPost(request, response);

        assertEquals(201, response.getStatus());
        assertTrue(response.getContentAsString().contains("Athlete successfully enrolled in challenge via JDBC transaction"));
    }

    @Test
    @DisplayName("POST /servlet/challenges/1/enroll for another userId as USER should return 403 Forbidden")
    void testDoPost_EnrollDifferentUser_Returns403() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        request.setPathInfo("/1/enroll");
        Map<String, Object> body = Map.of("userId", 999);
        request.setContent(objectMapper.writeValueAsBytes(body));
        MockHttpServletResponse response = new MockHttpServletResponse();

        challengeServlet.doPost(request, response);

        assertEquals(403, response.getStatus());
        verify(challengeJdbcService, never()).enrollAthleteInChallenge(anyLong(), anyLong());
    }

    @Test
    @DisplayName("PUT /servlet/challenges/1 as ADMIN should update challenge parameters")
    void testDoPut_Success() throws Exception {
        authenticateAs(adminUser);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("PUT");
        request.setPathInfo("/1");
        Map<String, Object> body = Map.of("title", "Updated Iron Titan", "targetValue", 12000);
        request.setContent(objectMapper.writeValueAsBytes(body));
        MockHttpServletResponse response = new MockHttpServletResponse();

        FitnessChallenge updated = new FitnessChallenge("Updated Iron Titan", "Burn 12,000 kcal",
                TargetMetric.CALORIES, 12000, LocalDateTime.now(), LocalDateTime.now().plusDays(30),
                null, "CHALLENGER", 500);
        updated.setId(1L);

        when(challengeJdbcService.updateChallenge(eq(1L), anyMap())).thenReturn(true);
        when(challengeJdbcService.getChallengeById(1L)).thenReturn(Optional.of(updated));

        challengeServlet.doPut(request, response);

        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("Challenge updated successfully via JDBC"));
        assertTrue(response.getContentAsString().contains("Updated Iron Titan"));
    }

    @Test
    @DisplayName("PUT /servlet/challenges/1 as USER should return 403 Forbidden")
    void testDoPut_NonAdmin_Returns403() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("PUT");
        request.setPathInfo("/1");
        request.setContent(objectMapper.writeValueAsBytes(Map.of("title", "Hacked")));
        MockHttpServletResponse response = new MockHttpServletResponse();

        challengeServlet.doPut(request, response);

        assertEquals(403, response.getStatus());
        verify(challengeJdbcService, never()).updateChallenge(anyLong(), anyMap());
    }

    @Test
    @DisplayName("DELETE /servlet/challenges/1 as ADMIN should soft-delete challenge")
    void testDoDelete_Success() throws Exception {
        authenticateAs(adminUser);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("DELETE");
        request.setPathInfo("/1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        when(challengeJdbcService.deleteChallenge(1L)).thenReturn(true);

        challengeServlet.doDelete(request, response);

        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("Challenge deleted successfully via JDBC"));
    }

    @Test
    @DisplayName("DELETE /servlet/challenges/1 as USER should return 403 Forbidden")
    void testDoDelete_NonAdmin_Returns403() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("DELETE");
        request.setPathInfo("/1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        challengeServlet.doDelete(request, response);

        assertEquals(403, response.getStatus());
        verify(challengeJdbcService, never()).deleteChallenge(anyLong());
    }

    @Test
    @DisplayName("GET /servlet/challenges without authentication should return 401 Unauthorized")
    void testDoGet_Unauthenticated_Returns401() throws Exception {
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setPathInfo("/");
        MockHttpServletResponse response = new MockHttpServletResponse();

        challengeServlet.doGet(request, response);

        assertEquals(401, response.getStatus());
    }
}
