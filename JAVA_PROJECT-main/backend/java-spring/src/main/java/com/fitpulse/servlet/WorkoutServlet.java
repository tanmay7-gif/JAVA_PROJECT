package com.fitpulse.servlet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fitpulse.model.WorkoutLog;
import com.fitpulse.model.enums.Intensity;
import com.fitpulse.model.enums.WorkoutType;
import com.fitpulse.service.jdbc.IUserJdbcService;
import com.fitpulse.service.jdbc.IWorkoutJdbcService;
import com.fitpulse.servlet.ServletSecurityHelper.AuthenticatedCaller;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Native Java HttpServlet managing Workout CRUD and Atomic Transactions via JDBC Service layer.
 * Enforces authentication, resource ownership (USER), and administrator override (ADMIN).
 */
@Component
@WebServlet(
        name = "WorkoutServlet",
        urlPatterns = {
                "/servlet/workouts/*",
                "/api/servlet/workouts/*",
                "/api/v1/servlets/workouts/*"
        }
)
public class WorkoutServlet extends HttpServlet {

    private final IWorkoutJdbcService workoutJdbcService;
    private final IUserJdbcService userJdbcService;
    private final ObjectMapper objectMapper;

    @Autowired
    public WorkoutServlet(IWorkoutJdbcService workoutJdbcService, IUserJdbcService userJdbcService) {
        this.workoutJdbcService = workoutJdbcService;
        this.userJdbcService = userJdbcService;
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    public WorkoutServlet(IWorkoutJdbcService workoutJdbcService) {
        this(workoutJdbcService, null);
    }

    @Override
    public void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String pathInfo = req.getPathInfo();
        String idParam = req.getParameter("id");
        String userIdParam = req.getParameter("userId");

        try {
            AuthenticatedCaller caller = ServletSecurityHelper.requireAuthenticated(req, resp, userJdbcService, objectMapper);
            if (caller == null) {
                return;
            }

            boolean hasPathId = pathInfo != null && !pathInfo.equals("/") && !pathInfo.isBlank();
            boolean hasQueryId = idParam != null && !idParam.isBlank();

            if (hasPathId || hasQueryId) {
                Long workoutId = ServletSecurityHelper.parseIdFromRequest(req);
                Optional<WorkoutLog> logOpt = workoutJdbcService.getWorkoutById(workoutId);

                if (logOpt.isEmpty()) {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    objectMapper.writeValue(resp.getWriter(),
                            ServletSecurityHelper.wrapResponse(false, "Workout not found with ID: " + workoutId, null));
                    return;
                }

                Long ownerId = logOpt.get().getUser() != null ? logOpt.get().getUser().getId() : null;
                if (!ServletSecurityHelper.requireOwnerOrAdmin(caller, ownerId, resp, objectMapper,
                        "Access denied: You can only view your own workout records.")) {
                    return;
                }

                resp.setStatus(HttpServletResponse.SC_OK);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(true, "Workout session found via JDBC", logOpt.get()));
            } else if (userIdParam != null && !userIdParam.isBlank()) {
                Long requestedUserId = Long.parseLong(userIdParam.trim());
                if (!ServletSecurityHelper.requireOwnerOrAdmin(caller, requestedUserId, resp, objectMapper,
                        "Access denied: You cannot view another athlete's workout history.")) {
                    return;
                }

                List<WorkoutLog> userWorkouts = workoutJdbcService.getWorkoutsByUserId(requestedUserId);
                resp.setStatus(HttpServletResponse.SC_OK);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(true, "Workouts retrieved for athlete #" + requestedUserId, userWorkouts));
            } else if (caller.isAdmin()) {
                int limit = ServletSecurityHelper.parseParam(req.getParameter("limit"), 50);
                int offset = ServletSecurityHelper.parseParam(req.getParameter("offset"), 0);

                List<WorkoutLog> all = workoutJdbcService.getAllWorkouts(limit, offset);
                resp.setStatus(HttpServletResponse.SC_OK);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(true, "Workouts retrieved successfully via JDBC", all));
            } else {
                if (caller.user() == null || caller.user().getId() == null) {
                    ServletSecurityHelper.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Forbidden",
                            "Access denied: Unable to verify authenticated athlete identity.", objectMapper);
                    return;
                }

                List<WorkoutLog> ownWorkouts = workoutJdbcService.getWorkoutsByUserId(caller.user().getId());
                resp.setStatus(HttpServletResponse.SC_OK);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(true, "Workouts retrieved successfully via JDBC", ownWorkouts));
            }
        } catch (SQLException ex) {
            ServletSecurityHelper.handleSqlException(resp, ex, objectMapper);
        } catch (NumberFormatException ex) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            objectMapper.writeValue(resp.getWriter(),
                    ServletSecurityHelper.wrapResponse(false, "Invalid numeric ID format", null));
        }
    }

    @Override
    public void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        try {
            AuthenticatedCaller caller = ServletSecurityHelper.requireAuthenticated(req, resp, userJdbcService, objectMapper);
            if (caller == null) {
                return;
            }

            Map<?, ?> payload = objectMapper.readValue(req.getReader(), Map.class);
            Number userIdNum = (Number) payload.get("userId");
            String workoutTypeStr = (String) payload.get("workoutType");
            Number durationNum = (Number) payload.get("durationMinutes");
            String intensityStr = (String) payload.get("intensity");
            Number caloriesNum = (Number) payload.get("caloriesBurned");
            Number volumeNum = (Number) payload.get("volumeKg");
            String notes = (String) payload.get("notes");
            Number xpAwardNum = (Number) payload.get("xpAward");

            Long userId;
            if (caller.isAdmin()) {
                if (userIdNum != null) {
                    userId = userIdNum.longValue();
                } else if (caller.user() != null && caller.user().getId() != null) {
                    userId = caller.user().getId();
                } else {
                    userId = null;
                }
            } else {
                if (caller.user() == null || caller.user().getId() == null) {
                    ServletSecurityHelper.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Forbidden",
                            "Access denied: Unable to verify authenticated athlete identity.", objectMapper);
                    return;
                }
                Long authenticatedUserId = caller.user().getId();
                if (userIdNum != null && !authenticatedUserId.equals(userIdNum.longValue())) {
                    ServletSecurityHelper.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Forbidden",
                            "Access denied: You can only log workouts for your own account.", objectMapper);
                    return;
                }
                // Bind strictly to the authenticated caller's userId
                userId = authenticatedUserId;
            }

            if (userId == null || workoutTypeStr == null || durationNum == null) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(false, "userId, workoutType, and durationMinutes are required fields", null));
                return;
            }

            WorkoutType workoutType = WorkoutType.valueOf(workoutTypeStr.trim().toUpperCase());
            Intensity intensity = intensityStr != null ? Intensity.valueOf(intensityStr.trim().toUpperCase()) : Intensity.MEDIUM;
            int durationMinutes = durationNum.intValue();
            Integer caloriesBurned = caloriesNum != null ? caloriesNum.intValue() : null;
            Double volumeKg = volumeNum != null ? volumeNum.doubleValue() : 0.0;
            int xpAward = xpAwardNum != null ? xpAwardNum.intValue() : 50;

            WorkoutLog saved = workoutJdbcService.logWorkoutSession(
                    userId,
                    workoutType,
                    durationMinutes,
                    intensity,
                    caloriesBurned,
                    volumeKg,
                    notes,
                    xpAward
            );

            resp.setStatus(HttpServletResponse.SC_CREATED);
            objectMapper.writeValue(resp.getWriter(),
                    ServletSecurityHelper.wrapResponse(true, "Workout session logged and XP awarded via JDBC transaction", saved));
        } catch (SQLException ex) {
            ServletSecurityHelper.handleSqlException(resp, ex, objectMapper);
        } catch (IllegalArgumentException ex) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            objectMapper.writeValue(resp.getWriter(),
                    ServletSecurityHelper.wrapResponse(false, ex.getMessage(), null));
        }
    }

    @Override
    public void doPut(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        try {
            AuthenticatedCaller caller = ServletSecurityHelper.requireAuthenticated(req, resp, userJdbcService, objectMapper);
            if (caller == null) {
                return;
            }

            Long workoutId = ServletSecurityHelper.parseIdFromRequest(req);
            Optional<WorkoutLog> existingOpt = workoutJdbcService.getWorkoutById(workoutId);
            if (existingOpt.isEmpty()) {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(false, "Workout not found with ID: " + workoutId, null));
                return;
            }

            Long ownerId = existingOpt.get().getUser() != null ? existingOpt.get().getUser().getId() : null;
            if (!ServletSecurityHelper.requireOwnerOrAdmin(caller, ownerId, resp, objectMapper,
                    "Access denied: You can only modify your own workout records.")) {
                return;
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> rawPayload = objectMapper.readValue(req.getReader(), Map.class);
            Map<String, Object> payload = new java.util.HashMap<>(rawPayload);

            Object payloadUserIdObj = payload.get("userId");
            if (!caller.isAdmin() && payloadUserIdObj instanceof Number payloadUserIdNum) {
                if (caller.user() == null || !caller.user().getId().equals(payloadUserIdNum.longValue())) {
                    ServletSecurityHelper.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Forbidden",
                            "Access denied: Cannot reassign workout ownership to another athlete.", objectMapper);
                    return;
                }
            }
            payload.remove("userId");
            payload.remove("user");

            boolean updated = workoutJdbcService.updateWorkout(workoutId, payload);
            if (updated) {
                Optional<WorkoutLog> updatedLog = workoutJdbcService.getWorkoutById(workoutId);
                resp.setStatus(HttpServletResponse.SC_OK);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(true, "Workout telemetry updated successfully via JDBC", updatedLog.orElse(null)));
            } else {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(false, "Workout not found with ID: " + workoutId, null));
            }
        } catch (SQLException ex) {
            ServletSecurityHelper.handleSqlException(resp, ex, objectMapper);
        } catch (Exception ex) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            objectMapper.writeValue(resp.getWriter(),
                    ServletSecurityHelper.wrapResponse(false, "Invalid update payload: " + ex.getMessage(), null));
        }
    }

    @Override
    public void doDelete(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        try {
            AuthenticatedCaller caller = ServletSecurityHelper.requireAuthenticated(req, resp, userJdbcService, objectMapper);
            if (caller == null) {
                return;
            }

            Long workoutId = ServletSecurityHelper.parseIdFromRequest(req);
            Optional<WorkoutLog> existingOpt = workoutJdbcService.getWorkoutById(workoutId);
            if (existingOpt.isEmpty()) {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(false, "Workout record not found or already deleted: " + workoutId, null));
                return;
            }

            Long ownerId = existingOpt.get().getUser() != null ? existingOpt.get().getUser().getId() : null;
            if (!ServletSecurityHelper.requireOwnerOrAdmin(caller, ownerId, resp, objectMapper,
                    "Access denied: You can only delete your own workout records.")) {
                return;
            }

            boolean deleted = workoutJdbcService.deleteWorkout(workoutId);

            if (deleted) {
                resp.setStatus(HttpServletResponse.SC_OK);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(true, "Workout session deleted via JDBC", null));
            } else {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(false, "Workout record not found or already deleted: " + workoutId, null));
            }
        } catch (SQLException ex) {
            ServletSecurityHelper.handleSqlException(resp, ex, objectMapper);
        } catch (NumberFormatException ex) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            objectMapper.writeValue(resp.getWriter(),
                    ServletSecurityHelper.wrapResponse(false, "Invalid workout ID in request path", null));
        }
    }

    Long getAuthenticatedUserId(HttpServletRequest request) throws SQLException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        String userEmail = null;
        if (auth != null && auth.isAuthenticated()
                && !(auth instanceof AnonymousAuthenticationToken)
                && !"anonymousUser".equals(auth.getPrincipal())) {
            userEmail = auth.getName();
        } else if (request != null && request.getUserPrincipal() != null) {
            userEmail = request.getUserPrincipal().getName();
        }
        if (userEmail == null || userEmail.isBlank() || userJdbcService == null) {
            return null;
        }
        return userJdbcService.getUserByEmail(userEmail)
                .map(com.fitpulse.model.User::getId)
                .orElse(null);
    }

    boolean isCallerAdmin(HttpServletRequest request) {
        if (request != null && request.isUserInRole("ADMIN")) {
            return true;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return false;
        }
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(a -> "ROLE_ADMIN".equals(a) || "ADMIN".equals(a));
    }
}
