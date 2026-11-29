package com.fitpulse.servlet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fitpulse.dto.UserResponseDto;
import com.fitpulse.model.User;
import com.fitpulse.model.enums.Role;
import com.fitpulse.service.jdbc.IUserJdbcService;
import com.fitpulse.servlet.ServletSecurityHelper.AuthenticatedCaller;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Native Java HttpServlet managing User CRUD operations via JDBC Service layer.
 * Enforces JWT/Spring Security authentication and ROLE_ADMIN authorization on all user-management endpoints.
 */
@Component
@WebServlet(
        name = "UserServlet",
        urlPatterns = {
                "/servlet/users/*",
                "/api/servlet/users/*",
                "/servlet/admin/users/*",
                "/api/servlet/admin/users/*",
                "/api/v1/servlets/users/*",
                "/api/v1/servlets/admin/users/*"
        }
)
public class UserServlet extends HttpServlet {

    private final IUserJdbcService userJdbcService;
    private final ObjectMapper objectMapper;

    public UserServlet(IUserJdbcService userJdbcService) {
        this.userJdbcService = userJdbcService;
        this.objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    }

    @Override
    public void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String pathInfo = req.getPathInfo();
        String idParam = req.getParameter("id");

        try {
            AuthenticatedCaller caller = ServletSecurityHelper.requireAuthenticated(req, resp, userJdbcService, objectMapper);
            if (!ServletSecurityHelper.requireAdmin(caller, resp, objectMapper)) {
                return;
            }

            boolean hasPathId = pathInfo != null && !pathInfo.equals("/") && !pathInfo.isBlank();
            boolean hasQueryId = idParam != null && !idParam.isBlank();

            if (!hasPathId && !hasQueryId) {
                int limit = ServletSecurityHelper.parseParam(req.getParameter("limit"), 50);
                int offset = ServletSecurityHelper.parseParam(req.getParameter("offset"), 0);

                List<UserResponseDto> users = UserResponseDto.fromEntities(userJdbcService.getAllUsers(limit, offset));
                resp.setStatus(HttpServletResponse.SC_OK);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(true, "Users retrieved successfully via JDBC", users));
            } else {
                Long userId = ServletSecurityHelper.parseIdFromRequest(req);
                Optional<User> userOpt = userJdbcService.getUserById(userId);

                if (userOpt.isPresent()) {
                    resp.setStatus(HttpServletResponse.SC_OK);
                    objectMapper.writeValue(resp.getWriter(),
                            ServletSecurityHelper.wrapResponse(true, "User found via JDBC", UserResponseDto.fromEntity(userOpt.get())));
                } else {
                    resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                    objectMapper.writeValue(resp.getWriter(),
                            ServletSecurityHelper.wrapResponse(false, "User not found with ID: " + userId, null));
                }
            }
        } catch (SQLException ex) {
            ServletSecurityHelper.handleSqlException(resp, ex, objectMapper);
        } catch (NumberFormatException ex) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            objectMapper.writeValue(resp.getWriter(),
                    ServletSecurityHelper.wrapResponse(false, "Invalid numeric user ID in request path", null));
        }
    }

    @Override
    public void doPost(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        resp.setContentType("application/json;charset=UTF-8");

        try {
            AuthenticatedCaller caller = ServletSecurityHelper.requireAuthenticated(req, resp, userJdbcService, objectMapper);
            if (!ServletSecurityHelper.requireAdmin(caller, resp, objectMapper)) {
                return;
            }

            Map<?, ?> rawPayload = objectMapper.readValue(req.getReader(), Map.class);
            String name = (String) rawPayload.get("name");
            String email = (String) rawPayload.get("email");
            String rawPassword = (String) rawPayload.get("password");
            String roleStr = (String) rawPayload.get("role");
            String avatarUrl = (String) rawPayload.get("avatarUrl");

            if (name == null || name.isBlank() || email == null || email.isBlank() || rawPassword == null || rawPassword.isBlank()) {
                resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(false, "Name, email, and password are required fields", null));
                return;
            }

            Role role = Role.USER;
            if (roleStr != null) {
                try {
                    role = Role.valueOf(roleStr.trim().toUpperCase());
                } catch (IllegalArgumentException ignored) {
                }
            }

            User created = userJdbcService.registerUser(name, email, rawPassword, role, avatarUrl);

            resp.setStatus(HttpServletResponse.SC_CREATED);
            objectMapper.writeValue(resp.getWriter(),
                    ServletSecurityHelper.wrapResponse(true, "Athlete account successfully created via JDBC", UserResponseDto.fromEntity(created)));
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

            Long userId = ServletSecurityHelper.parseIdFromRequest(req);
            @SuppressWarnings("unchecked")
            Map<String, Object> payload = objectMapper.readValue(req.getReader(), Map.class);

            if (caller.user() != null && caller.user().getId() != null && caller.user().getId().equals(userId)) {
                if (Boolean.FALSE.equals(payload.get("isActive"))) {
                    ServletSecurityHelper.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Bad Request",
                            "Administrators cannot deactivate their own account.", objectMapper);
                    return;
                }
                Object roleObj = payload.get("role");
                if (roleObj instanceof String roleStr && !"ADMIN".equalsIgnoreCase(roleStr.trim())) {
                    ServletSecurityHelper.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Bad Request",
                            "Administrators cannot demote their own role.", objectMapper);
                    return;
                }
            }

            boolean updated = userJdbcService.updateUser(userId, payload);
            if (updated) {
                Optional<User> updatedUser = userJdbcService.getUserById(userId);
                resp.setStatus(HttpServletResponse.SC_OK);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(true, "User updated successfully via JDBC", updatedUser.map(UserResponseDto::fromEntity).orElse(null)));
            } else {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(false, "User not found with ID: " + userId, null));
            }
        } catch (SQLException ex) {
            ServletSecurityHelper.handleSqlException(resp, ex, objectMapper);
        } catch (NumberFormatException ex) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            objectMapper.writeValue(resp.getWriter(),
                    ServletSecurityHelper.wrapResponse(false, "Invalid user ID format in path", null));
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

            Long userId = ServletSecurityHelper.parseIdFromRequest(req);
            if (caller.user() != null && caller.user().getId() != null && caller.user().getId().equals(userId)) {
                ServletSecurityHelper.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Bad Request",
                        "Administrators cannot delete their own account.", objectMapper);
                return;
            }

            boolean deleted = userJdbcService.deleteUser(userId);

            if (deleted) {
                resp.setStatus(HttpServletResponse.SC_OK);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(true, "User successfully deleted via JDBC", null));
            } else {
                resp.setStatus(HttpServletResponse.SC_NOT_FOUND);
                objectMapper.writeValue(resp.getWriter(),
                        ServletSecurityHelper.wrapResponse(false, "User not found or already deleted: " + userId, null));
            }
        } catch (SQLException ex) {
            ServletSecurityHelper.handleSqlException(resp, ex, objectMapper);
        } catch (NumberFormatException ex) {
            resp.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            objectMapper.writeValue(resp.getWriter(),
                    ServletSecurityHelper.wrapResponse(false, "Invalid user ID in request path", null));
        }
    }
}
