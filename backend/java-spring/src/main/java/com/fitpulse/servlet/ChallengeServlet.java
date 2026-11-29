package com.fitpulse.servlet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fitpulse.model.FitnessChallenge;
import com.fitpulse.model.enums.ChallengeStatus;
import com.fitpulse.model.enums.TargetMetric;
import com.fitpulse.service.jdbc.IChallengeJdbcService;
import com.fitpulse.service.jdbc.IUserJdbcService;
import com.fitpulse.servlet.ServletSecurityHelper.AuthenticatedCaller;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Native Java HttpServlet managing Challenge CRUD and Atomic Enrollment Transactions via JDBC Service layer.
 * Enforces authentication, ownership for enrollment, and ROLE_ADMIN authorization for challenge creation/modification/deletion.
 */
@Component
@WebServlet(
        name = "ChallengeServlet",
        urlPatterns = {
                "/servlet/challenges/*",
                "/api/servlet/challenges/*",
                "/api/v1/servlets/challenges/*"
        }
)
public class ChallengeServlet extends HttpServlet {

    private final IChallengeJdbcService challengeJdbcService;
    private final IUserJdbcService userJdbcService;
    private final ObjectMapper objectMapper;

    @Autowired
    public ChallengeServlet(IChallengeJdbcService challengeJdbcService, IUserJdbcService userJdbcService) {
        this.challengeJdbcService = challengeJdbcService;
        this.userJdbcService = userJdbcService;
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    public ChallengeServlet(IChallengeJdbcService challengeJdbcService) {
        this(challengeJdbcService, null);
    }

    @Override
    public void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String pathInfo = req.getPathInfo();
        String idParam = req.getParameter("id");
        String activeParam = req.getParameter("active");

        try {
            AuthenticatedCaller caller = ServletSecurityHelper.requireAuthenticated(req, resp, userJdbcService, objectMapper);
            if (caller == null) {
                return;
            }

            if (pathInfo != null && !pathInfo.equals("/") && !pathInfo.isBlank()) {
                String cleanPath = pathInfo.startsWith("/") ? pathInfo.substring(1) : pathInfo;

                if ("active".equalsIgnoreCase(cleanPath)) {
                    List<FitnessChallenge> active = challengeJdbcService.getActiveChallenges();
                    resp.setStatus(HttpServletResponse.SC_OK);
                    objectMapper.writeValue(resp.getWriter(),
                            ServletSecurityHelper.wrapResponse(true, "Active challenges retrieved via JDBC", active));
                    return;
                }

                Long challengeId = ServletSecurityHelper.parseIdFromRequest(req);
                Optional<FitnessChallenge> challengeOpt = challengeJdbcService.getChallengeById(challengeId);

                if (challengeOpt.isPresent()) {
                    resp.setStatus(HttpServletResponse.SC_OK);
                    objectMapper.writeValue(resp.getWriter(),
                            ServletSecurityHelper.wrapResponse(true, "Challenge found via JDBC", challengeOpt.get()));
                } else {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    objectMapper.writeValue(resp.getWriter(),
                            ServletSecurityHelper.wrapResponse(false, "Challenge not found with ID: " + challengeId, null));
                }
            } else if (idParam != null && !idParam.isBlank()) {
                Long challengeId = ServletSecurityHelper.parseIdFromRequest(req);
                Optional<FitnessChallenge> challengeOpt = challengeJdbcService.getChallengeById(challengeId);

                if (challengeOpt.isPresent()) {
                    resp.setStatus(HttpServletResponse.SC_OK);
                    objectMapper.writeValue(resp.getWriter(),
                            ServletSecurityHelper.wrapResponse(true, "Challenge found via JDBC", challengeOpt.get()));
                } else {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    objectMapper.writeValue(resp.getWriter(),
                            ServletSecurityHelper.wrapResponse(false, "Challenge not found with ID: " + challengeId, null));
                }
            } else if ("true".equalsIgnoreCase(activeParam)) {
                List<FitnessChallenge> active = challengeJdbcService.getActiveChallenges();
                resp.setStatus(HttpServletResponse.SC_OK);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(true, "Active challenges retrieved via JDBC", active));
            } else {
                List<FitnessChallenge> all = challengeJdbcService.getAllChallenges();
                resp.setStatus(HttpServletResponse.SC_OK);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(true, "All challenges retrieved via JDBC", all));
            }
        } catch (SQLException ex) {
            ServletSecurityHelper.handleSqlException(resp, ex, objectMapper);
        } catch (NumberFormatException ex) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            objectMapper.writeValue(resp.getWriter(),
                    ServletSecurityHelper.wrapResponse(false, "Invalid numeric challenge ID in request path", null));
        }
    }

    @Override
    public void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String pathInfo = req.getPathInfo();

        try {
            AuthenticatedCaller caller = ServletSecurityHelper.requireAuthenticated(req, resp, userJdbcService, objectMapper);
            if (caller == null) {
                return;
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> payload = objectMapper.readValue(req.getReader(), Map.class);

            boolean isEnrollPath = pathInfo != null
                    && (pathInfo.endsWith("/enroll") || pathInfo.endsWith("/enroll/"));
            String action = (String) payload.get("action");

            if (isEnrollPath || "ENROLL".equalsIgnoreCase(action)) {
                Long challengeId;
                if (isEnrollPath) {
                    if ("/enroll".equals(pathInfo) || "/enroll/".equals(pathInfo)) {
                        Number cId = (Number) payload.get("challengeId");
                        if (cId == null) {
                            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                            objectMapper.writeValue(resp.getWriter(),
                                    ServletSecurityHelper.wrapResponse(false, "challengeId is required for enrollment", null));
                            return;
                        }
                        challengeId = cId.longValue();
                    } else {
                        challengeId = ServletSecurityHelper.parseIdFromRequest(req);
                    }
                } else {
                    Number cId = (Number) payload.get("challengeId");
                    if (cId == null) {
                        resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                        objectMapper.writeValue(resp.getWriter(),
                                ServletSecurityHelper.wrapResponse(false, "challengeId is required for enrollment", null));
                        return;
                    }
                    challengeId = cId.longValue();
                }

                Number userIdNum = (Number) payload.get("userId");
                Long userId;
                if (userIdNum != null) {
                    userId = userIdNum.longValue();
                    if (!ServletSecurityHelper.requireOwnerOrAdmin(caller, userId, resp, objectMapper,
                            "Access denied: You can only enroll your own account in a challenge.")) {
                        return;
                    }
                } else if (caller.user() != null && caller.user().getId() != null) {
                    userId = caller.user().getId();
                } else {
                    resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                    objectMapper.writeValue(resp.getWriter(),
                            ServletSecurityHelper.wrapResponse(false, "userId is required for challenge enrollment", null));
                    return;
                }

                boolean enrolled = challengeJdbcService.enrollAthleteInChallenge(userId, challengeId);

                if (enrolled) {
                    resp.setStatus(HttpServletResponse.SC_CREATED);
                    objectMapper.writeValue(resp.getWriter(),
                            ServletSecurityHelper.wrapResponse(true, "Athlete successfully enrolled in challenge via JDBC transaction", null));
                } else {
                    resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                    objectMapper.writeValue(resp.getWriter(),
                            ServletSecurityHelper.wrapResponse(false, "Athlete is already enrolled in challenge #" + challengeId, null));
                }
                return;
            }

            // Creating a new challenge is strictly restricted to Administrators
            if (!ServletSecurityHelper.requireAdmin(caller, resp, objectMapper)) {
                return;
            }

            String title = (String) payload.get("title");
            String description = (String) payload.get("description");
            String targetMetricStr = (String) payload.get("targetMetric");
            Number targetValueNum = (Number) payload.get("targetValue");
            Number rewardXpNum = (Number) payload.get("rewardXp");
            String badgeIconUrl = (String) payload.get("badgeIconUrl");
            String rewardBadge = (String) payload.get("rewardBadge");
            String statusStr = (String) payload.get("status");

            if (title == null || title.isBlank() || targetValueNum == null) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(false, "title and targetValue are required fields", null));
                return;
            }

            TargetMetric metric = TargetMetric.CALORIES;
            if (targetMetricStr != null) {
                try {
                    metric = TargetMetric.valueOf(targetMetricStr.trim().toUpperCase());
                } catch (IllegalArgumentException ignored) {
                }
            }

            ChallengeStatus status = ChallengeStatus.ACTIVE;
            if (statusStr != null) {
                try {
                    status = ChallengeStatus.valueOf(statusStr.trim().toUpperCase());
                } catch (IllegalArgumentException ignored) {
                }
            }

            LocalDateTime now = LocalDateTime.now();
            FitnessChallenge challenge = new FitnessChallenge(
                    title.trim(),
                    description,
                    metric,
                    targetValueNum.intValue(),
                    now,
                    now.plusDays(30),
                    badgeIconUrl != null ? badgeIconUrl : "/badges/default.png",
                    rewardBadge != null ? rewardBadge : "CHALLENGER",
                    rewardXpNum != null ? rewardXpNum.intValue() : 250
            );
            challenge.setStatus(status);

            FitnessChallenge created = challengeJdbcService.createChallenge(challenge);
            resp.setStatus(HttpServletResponse.SC_CREATED);
            objectMapper.writeValue(resp.getWriter(),
                    ServletSecurityHelper.wrapResponse(true, "Challenge successfully created via JDBC", created));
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
            if (!ServletSecurityHelper.requireAdmin(caller, resp, objectMapper)) {
                return;
            }

            Long challengeId = ServletSecurityHelper.parseIdFromRequest(req);
            @SuppressWarnings("unchecked")
            Map<String, Object> payload = objectMapper.readValue(req.getReader(), Map.class);

            boolean updated = challengeJdbcService.updateChallenge(challengeId, payload);
            if (updated) {
                Optional<FitnessChallenge> updatedChallenge = challengeJdbcService.getChallengeById(challengeId);
                resp.setStatus(HttpServletResponse.SC_OK);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(true, "Challenge updated successfully via JDBC", updatedChallenge.orElse(null)));
            } else {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(false, "Challenge not found with ID: " + challengeId, null));
            }
        } catch (SQLException ex) {
            ServletSecurityHelper.handleSqlException(resp, ex, objectMapper);
        } catch (NumberFormatException ex) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            objectMapper.writeValue(resp.getWriter(),
                    ServletSecurityHelper.wrapResponse(false, "Invalid challenge ID in request path", null));
        }
    }

    @Override
    public void doDelete(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        try {
            AuthenticatedCaller caller = ServletSecurityHelper.requireAuthenticated(req, resp, userJdbcService, objectMapper);
            if (!ServletSecurityHelper.requireAdmin(caller, resp, objectMapper)) {
                return;
            }

            Long challengeId = ServletSecurityHelper.parseIdFromRequest(req);
            boolean deleted = challengeJdbcService.deleteChallenge(challengeId);

            if (deleted) {
                resp.setStatus(HttpServletResponse.SC_OK);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(true, "Challenge deleted successfully via JDBC", null));
            } else {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(false, "Challenge not found or already deleted: " + challengeId, null));
            }
        } catch (SQLException ex) {
            ServletSecurityHelper.handleSqlException(resp, ex, objectMapper);
        } catch (NumberFormatException ex) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            objectMapper.writeValue(resp.getWriter(),
                    ServletSecurityHelper.wrapResponse(false, "Invalid challenge ID in request path", null));
        }
    }
}
