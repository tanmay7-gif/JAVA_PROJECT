package com.fitpulse.servlet;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitpulse.model.User;
import com.fitpulse.service.jdbc.IUserJdbcService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Shared authentication, role-based access control (RBAC), ownership verification,
 * and JSON response helper for native Jakarta HttpServlets.
 */
final class ServletSecurityHelper {

    private ServletSecurityHelper() {
    }

    record AuthenticatedCaller(String username, boolean isAdmin, User user) {
    }

    static AuthenticatedCaller requireAuthenticated(
            HttpServletRequest req,
            HttpServletResponse resp,
            IUserJdbcService userJdbcService,
            ObjectMapper objectMapper) throws IOException, SQLException {

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean hasSpringAuth = auth != null
                && auth.isAuthenticated()
                && !(auth instanceof AnonymousAuthenticationToken)
                && !"anonymousUser".equals(auth.getPrincipal());

        String username;
        boolean isAdmin;

        if (hasSpringAuth) {
            username = auth.getName();
            isAdmin = req.isUserInRole("ADMIN") || auth.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .anyMatch(a -> "ROLE_ADMIN".equals(a) || "ADMIN".equals(a));
        } else if (req.getUserPrincipal() != null) {
            username = req.getUserPrincipal().getName();
            isAdmin = req.isUserInRole("ADMIN");
        } else {
            writeError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Unauthorized",
                    "Full authentication is required to access this servlet resource. Please supply a valid Bearer token.",
                    objectMapper);
            return null;
        }

        User resolvedUser = null;
        if (userJdbcService != null && username != null && !username.isBlank()) {
            Optional<User> userOpt = userJdbcService.getUserByEmail(username);
            if (userOpt.isPresent()) {
                resolvedUser = userOpt.get();
                if (!Boolean.TRUE.equals(resolvedUser.getIsActive())) {
                    writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Forbidden",
                            "User account is deactivated.", objectMapper);
                    return null;
                }
            }
        }

        return new AuthenticatedCaller(username, isAdmin, resolvedUser);
    }

    static boolean requireAdmin(
            AuthenticatedCaller caller,
            HttpServletResponse resp,
            ObjectMapper objectMapper) throws IOException {
        if (caller == null) {
            return false;
        }
        if (!caller.isAdmin()) {
            writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Forbidden",
                    "Access denied: Administrator privileges (ROLE_ADMIN) are required for this operation.",
                    objectMapper);
            return false;
        }
        return true;
    }

    static boolean requireOwnerOrAdmin(
            AuthenticatedCaller caller,
            Long ownerUserId,
            HttpServletResponse resp,
            ObjectMapper objectMapper,
            String deniedMessage) throws IOException {
        if (caller == null) {
            return false;
        }
        if (caller.isAdmin()) {
            return true;
        }
        if (caller.user() == null || caller.user().getId() == null
                || ownerUserId == null || !caller.user().getId().equals(ownerUserId)) {
            writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Forbidden", deniedMessage, objectMapper);
            return false;
        }
        return true;
    }

    static Long parseIdFromRequest(HttpServletRequest req) {
        String pathInfo = req.getPathInfo();
        if (pathInfo != null && !pathInfo.equals("/") && !pathInfo.isBlank()) {
            String clean = pathInfo.startsWith("/") ? pathInfo.substring(1) : pathInfo;
            if (clean.contains("/")) {
                clean = clean.substring(0, clean.indexOf("/"));
            }
            if (!clean.isBlank()) {
                return Long.parseLong(clean);
            }
        }
        String idParam = req.getParameter("id");
        if (idParam != null && !idParam.isBlank()) {
            return Long.parseLong(idParam.trim());
        }
        throw new NumberFormatException("Empty ID");
    }

    static int parseParam(String param, int defaultValue) {
        if (param == null || param.isBlank()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(param.trim());
        } catch (Exception e) {
            return defaultValue;
        }
    }

    static Map<String, Object> wrapResponse(boolean success, String message, Object data) {
        Map<String, Object> map = new HashMap<>();
        map.put("success", success);
        map.put("message", message);
        map.put("data", data);
        map.put("timestamp", LocalDateTime.now().toString());
        return map;
    }

    static void writeError(
            HttpServletResponse resp,
            int status,
            String error,
            String message,
            ObjectMapper objectMapper) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        resp.setStatus(status);
        Map<String, Object> body = wrapResponse(false, message, null);
        body.put("status", status);
        body.put("error", error);
        objectMapper.writeValue(resp.getWriter(), body);
    }

    static void handleSqlException(
            HttpServletResponse resp,
            SQLException ex,
            ObjectMapper objectMapper) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        resp.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        Map<String, Object> error = wrapResponse(false, "Database SQL error: " + ex.getMessage(), null);
        error.put("sqlState", ex.getSQLState());
        error.put("errorCode", ex.getErrorCode());
        objectMapper.writeValue(resp.getWriter(), error);
    }
}
