package com.fitpulse.servlet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitpulse.model.User;
import com.fitpulse.model.WorkoutLog;
import com.fitpulse.model.enums.Intensity;
import com.fitpulse.model.enums.Role;
import com.fitpulse.model.enums.WorkoutType;
import com.fitpulse.service.jdbc.IUserJdbcService;
import com.fitpulse.service.jdbc.IWorkoutJdbcService;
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
public class WorkoutServletTest {

    @Mock
    private IWorkoutJdbcService workoutJdbcService;

    @Mock
    private IUserJdbcService userJdbcService;

    private WorkoutServlet workoutServlet;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private User testUser;
    private User otherUser;
    private User adminUser;

    @BeforeEach
    void setUp() throws Exception {
        workoutServlet = new WorkoutServlet(workoutJdbcService, userJdbcService);
        testUser = new User("Athlete One", "athlete@fitpulse.com", "hash", Role.USER, null);
        testUser.setId(10L);

        otherUser = new User("Athlete Two", "other@fitpulse.com", "hash", Role.USER, null);
        otherUser.setId(20L);

        adminUser = new User("Admin", "admin@fitpulse.com", "hash", Role.ADMIN, null);
        adminUser.setId(99L);

        authenticateAs(testUser);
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
    @DisplayName("GET /servlet/workouts as ADMIN should return 200 OK and all workouts")
    void testDoGet_AllWorkouts() throws Exception {
        authenticateAs(adminUser);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setPathInfo("/");
        MockHttpServletResponse response = new MockHttpServletResponse();

        WorkoutLog log = new WorkoutLog(testUser, WorkoutType.STRENGTH, 45, Intensity.HIGH, 420, 1500.0, LocalDateTime.now(), "Leg day");
        log.setId(101L);

        when(workoutJdbcService.getAllWorkouts(50, 0)).thenReturn(List.of(log));

        workoutServlet.doGet(request, response);

        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("Workouts retrieved successfully via JDBC"));
        assertTrue(response.getContentAsString().contains("STRENGTH"));
    }

    @Test
    @DisplayName("GET /servlet/workouts as USER should scope results to own workouts")
    void testDoGet_UserScopedWorkouts() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setPathInfo("/");
        MockHttpServletResponse response = new MockHttpServletResponse();

        WorkoutLog log = new WorkoutLog(testUser, WorkoutType.STRENGTH, 45, Intensity.HIGH, 420, 1500.0, LocalDateTime.now(), "Leg day");
        log.setId(101L);

        when(workoutJdbcService.getWorkoutsByUserId(10L)).thenReturn(List.of(log));

        workoutServlet.doGet(request, response);

        assertEquals(200, response.getStatus());
        verify(workoutJdbcService, times(1)).getWorkoutsByUserId(10L);
        verify(workoutJdbcService, never()).getAllWorkouts(anyInt(), anyInt());
    }

    @Test
    @DisplayName("GET /servlet/workouts?userId=10 should return user specific workouts for owner")
    void testDoGet_ByUserId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setParameter("userId", "10");
        MockHttpServletResponse response = new MockHttpServletResponse();

        WorkoutLog log = new WorkoutLog(testUser, WorkoutType.CARDIO, 30, Intensity.MEDIUM, 300, 0.0, LocalDateTime.now(), "Morning run");
        log.setId(102L);

        when(workoutJdbcService.getWorkoutsByUserId(10L)).thenReturn(List.of(log));

        workoutServlet.doGet(request, response);

        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("Workouts retrieved for athlete #10"));
        assertTrue(response.getContentAsString().contains("CARDIO"));
    }

    @Test
    @DisplayName("GET /servlet/workouts?userId=20 as athlete #10 should return 403 Forbidden")
    void testDoGet_ByOtherUserId_Returns403() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setParameter("userId", "20");
        MockHttpServletResponse response = new MockHttpServletResponse();

        workoutServlet.doGet(request, response);

        assertEquals(403, response.getStatus());
        verify(workoutJdbcService, never()).getWorkoutsByUserId(20L);
    }

    @Test
    @DisplayName("GET /servlet/workouts/202 owned by another athlete should return 403 Forbidden")
    void testDoGet_ById_NotOwner_Returns403() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setPathInfo("/202");
        MockHttpServletResponse response = new MockHttpServletResponse();

        WorkoutLog otherLog = new WorkoutLog(otherUser, WorkoutType.CARDIO, 30, Intensity.LOW, 200, 0.0, LocalDateTime.now(), "Private");
        otherLog.setId(202L);
        when(workoutJdbcService.getWorkoutById(202L)).thenReturn(Optional.of(otherLog));

        workoutServlet.doGet(request, response);

        assertEquals(403, response.getStatus());
    }

    @Test
    @DisplayName("POST /servlet/workouts should log workout and award XP via JDBC transaction")
    void testDoPost_Success() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        Map<String, Object> body = Map.of(
                "userId", 10,
                "workoutType", "HIIT",
                "durationMinutes", 40,
                "intensity", "HIGH",
                "caloriesBurned", 500,
                "volumeKg", 0.0,
                "notes", "Tabata protocol"
        );
        request.setContent(objectMapper.writeValueAsBytes(body));
        MockHttpServletResponse response = new MockHttpServletResponse();

        WorkoutLog saved = new WorkoutLog(testUser, WorkoutType.HIIT, 40, Intensity.HIGH, 500, 0.0, LocalDateTime.now(), "Tabata protocol");
        saved.setId(103L);

        when(workoutJdbcService.logWorkoutSession(eq(10L), eq(WorkoutType.HIIT), eq(40), eq(Intensity.HIGH), eq(500), eq(0.0), eq("Tabata protocol"), anyInt()))
                .thenReturn(saved);

        workoutServlet.doPost(request, response);

        assertEquals(201, response.getStatus());
        assertTrue(response.getContentAsString().contains("Workout session logged and XP awarded via JDBC transaction"));
        assertTrue(response.getContentAsString().contains("HIIT"));
    }

    @Test
    @DisplayName("POST /servlet/workouts for another userId as non-admin should return 403 Forbidden")
    void testDoPost_ForOtherUser_Returns403() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        Map<String, Object> body = Map.of(
                "userId", 20,
                "workoutType", "HIIT",
                "durationMinutes", 40
        );
        request.setContent(objectMapper.writeValueAsBytes(body));
        MockHttpServletResponse response = new MockHttpServletResponse();

        workoutServlet.doPost(request, response);

        assertEquals(403, response.getStatus());
        verify(workoutJdbcService, never()).logWorkoutSession(any(), any(), anyInt(), any(), any(), any(), any(), anyInt());
    }

    @Test
    @DisplayName("POST /servlet/workouts with missing required fields should return 400 Bad Request")
    void testDoPost_MissingFields() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        Map<String, Object> body = Map.of("userId", 10);
        request.setContent(objectMapper.writeValueAsBytes(body));
        MockHttpServletResponse response = new MockHttpServletResponse();

        workoutServlet.doPost(request, response);

        assertEquals(400, response.getStatus());
        assertTrue(response.getContentAsString().contains("required fields"));
    }

    @Test
    @DisplayName("PUT /servlet/workouts/101 should update workout telemetry for owner")
    void testDoPut_Success() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("PUT");
        request.setPathInfo("/101");
        Map<String, Object> body = Map.of("durationMinutes", 55, "notes", "Updated workout duration");
        request.setContent(objectMapper.writeValueAsBytes(body));
        MockHttpServletResponse response = new MockHttpServletResponse();

        WorkoutLog updated = new WorkoutLog(testUser, WorkoutType.STRENGTH, 55, Intensity.HIGH, 500, 1600.0, LocalDateTime.now(), "Updated workout duration");
        updated.setId(101L);

        when(workoutJdbcService.updateWorkout(eq(101L), anyMap())).thenReturn(true);
        when(workoutJdbcService.getWorkoutById(101L)).thenReturn(Optional.of(updated));

        workoutServlet.doPut(request, response);

        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("Workout telemetry updated successfully via JDBC"));
        assertTrue(response.getContentAsString().contains("Updated workout duration"));
    }

    @Test
    @DisplayName("PUT /servlet/workouts/202 owned by another athlete should return 403 Forbidden")
    void testDoPut_NotOwner_Returns403() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("PUT");
        request.setPathInfo("/202");
        request.setContent(objectMapper.writeValueAsBytes(Map.of("durationMinutes", 90)));
        MockHttpServletResponse response = new MockHttpServletResponse();

        WorkoutLog otherLog = new WorkoutLog(otherUser, WorkoutType.STRENGTH, 40, Intensity.MEDIUM, 300, 1000.0, LocalDateTime.now(), "Other");
        otherLog.setId(202L);
        when(workoutJdbcService.getWorkoutById(202L)).thenReturn(Optional.of(otherLog));

        workoutServlet.doPut(request, response);

        assertEquals(403, response.getStatus());
        verify(workoutJdbcService, never()).updateWorkout(anyLong(), anyMap());
    }

    @Test
    @DisplayName("DELETE /servlet/workouts/101 should delete workout record for owner")
    void testDoDelete_Success() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("DELETE");
        request.setPathInfo("/101");
        MockHttpServletResponse response = new MockHttpServletResponse();

        WorkoutLog existing = new WorkoutLog(testUser, WorkoutType.STRENGTH, 45, Intensity.HIGH, 420, 1500.0, LocalDateTime.now(), "Leg day");
        existing.setId(101L);

        when(workoutJdbcService.getWorkoutById(101L)).thenReturn(Optional.of(existing));
        when(workoutJdbcService.deleteWorkout(101L)).thenReturn(true);

        workoutServlet.doDelete(request, response);

        assertEquals(200, response.getStatus());
        assertTrue(response.getContentAsString().contains("Workout session deleted via JDBC"));
    }

    @Test
    @DisplayName("DELETE /servlet/workouts/202 owned by another athlete should return 403 Forbidden")
    void testDoDelete_NotOwner_Returns403() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("DELETE");
        request.setPathInfo("/202");
        MockHttpServletResponse response = new MockHttpServletResponse();

        WorkoutLog otherLog = new WorkoutLog(otherUser, WorkoutType.STRENGTH, 45, Intensity.HIGH, 420, 1500.0, LocalDateTime.now(), "Leg day");
        otherLog.setId(202L);

        when(workoutJdbcService.getWorkoutById(202L)).thenReturn(Optional.of(otherLog));

        workoutServlet.doDelete(request, response);

        assertEquals(403, response.getStatus());
        verify(workoutJdbcService, never()).deleteWorkout(202L);
    }

    @Test
    @DisplayName("DELETE /servlet/workouts/202 as ADMIN should succeed with 200 OK")
    void testDoDelete_AdminOverride_Returns200() throws Exception {
        authenticateAs(adminUser);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("DELETE");
        request.setPathInfo("/202");
        MockHttpServletResponse response = new MockHttpServletResponse();

        WorkoutLog otherLog = new WorkoutLog(otherUser, WorkoutType.STRENGTH, 45, Intensity.HIGH, 420, 1500.0, LocalDateTime.now(), "Leg day");
        otherLog.setId(202L);

        when(workoutJdbcService.getWorkoutById(202L)).thenReturn(Optional.of(otherLog));
        when(workoutJdbcService.deleteWorkout(202L)).thenReturn(true);

        workoutServlet.doDelete(request, response);

        assertEquals(200, response.getStatus());
        verify(workoutJdbcService, times(1)).deleteWorkout(202L);
    }

    @Test
    @DisplayName("GET /servlet/workouts without authentication should return 401 Unauthorized")
    void testDoGet_Unauthenticated_Returns401() throws Exception {
        SecurityContextHolder.clearContext();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("GET");
        request.setPathInfo("/");
        MockHttpServletResponse response = new MockHttpServletResponse();

        workoutServlet.doGet(request, response);

        assertEquals(401, response.getStatus());
    }

    @Test
    @DisplayName("POST /servlet/workouts without userId in body should bind strictly to authenticated caller")
    void testDoPost_OmitsUserId_BindsToAuthenticatedCaller() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        Map<String, Object> body = Map.of(
                "workoutType", "CARDIO",
                "durationMinutes", 35,
                "intensity", "MEDIUM"
        );
        request.setContent(objectMapper.writeValueAsBytes(body));
        MockHttpServletResponse response = new MockHttpServletResponse();

        WorkoutLog saved = new WorkoutLog(testUser, WorkoutType.CARDIO, 35, Intensity.MEDIUM, 300, 0.0, LocalDateTime.now(), null);
        saved.setId(104L);

        when(workoutJdbcService.logWorkoutSession(eq(10L), eq(WorkoutType.CARDIO), eq(35), eq(Intensity.MEDIUM), isNull(), eq(0.0), isNull(), anyInt()))
                .thenReturn(saved);

        workoutServlet.doPost(request, response);

        assertEquals(201, response.getStatus());
        verify(workoutJdbcService).logWorkoutSession(eq(10L), eq(WorkoutType.CARDIO), eq(35), eq(Intensity.MEDIUM), isNull(), eq(0.0), isNull(), anyInt());
    }

    @Test
    @DisplayName("POST /servlet/workouts as ADMIN can log workout on behalf of another user")
    void testDoPost_AdminOnBehalfOfUser_Returns201() throws Exception {
        authenticateAs(adminUser);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("POST");
        Map<String, Object> body = Map.of(
                "userId", 20,
                "workoutType", "STRENGTH",
                "durationMinutes", 45
        );
        request.setContent(objectMapper.writeValueAsBytes(body));
        MockHttpServletResponse response = new MockHttpServletResponse();

        WorkoutLog saved = new WorkoutLog(otherUser, WorkoutType.STRENGTH, 45, Intensity.MEDIUM, 350, 0.0, LocalDateTime.now(), null);
        saved.setId(105L);

        when(workoutJdbcService.logWorkoutSession(eq(20L), eq(WorkoutType.STRENGTH), eq(45), eq(Intensity.MEDIUM), isNull(), eq(0.0), isNull(), anyInt()))
                .thenReturn(saved);

        workoutServlet.doPost(request, response);

        assertEquals(201, response.getStatus());
        verify(workoutJdbcService).logWorkoutSession(eq(20L), eq(WorkoutType.STRENGTH), eq(45), eq(Intensity.MEDIUM), isNull(), eq(0.0), isNull(), anyInt());
    }

    @Test
    @DisplayName("PUT /servlet/workouts/101 with tampered userId in body should return 403 Forbidden")
    void testDoPut_TamperedUserIdInPayload_Returns403() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod("PUT");
        request.setPathInfo("/101");
        request.setContent(objectMapper.writeValueAsBytes(Map.of("userId", 20, "durationMinutes", 60)));
        MockHttpServletResponse response = new MockHttpServletResponse();

        WorkoutLog ownLog = new WorkoutLog(testUser, WorkoutType.STRENGTH, 45, Intensity.HIGH, 420, 1500.0, LocalDateTime.now(), "Leg day");
        ownLog.setId(101L);
        when(workoutJdbcService.getWorkoutById(101L)).thenReturn(Optional.of(ownLog));

        workoutServlet.doPut(request, response);

        assertEquals(403, response.getStatus());
        verify(workoutJdbcService, never()).updateWorkout(anyLong(), anyMap());
    }
}
