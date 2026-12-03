package com.quizcraft.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizcraft.model.Models.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class ApiSessionInterceptor implements HandlerInterceptor {
    public static final String USER_SESSION_ATTRIBUTE = "quizcraftUser";
    private static final String API_PREFIX = "/api/";
    private final ObjectMapper objectMapper;

    public ApiSessionInterceptor(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        String path = request.getRequestURI();
        String method = request.getMethod();
        if (!path.startsWith(API_PREFIX) || ("/api/auth/login".equals(path) && "POST".equals(method))) {
            return true;
        }

        HttpSession session = request.getSession(false);
        Object principal = session == null ? null : session.getAttribute(USER_SESSION_ATTRIBUTE);
        if (!(principal instanceof User user)) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "Authentication required");
            return false;
        }

        if (requiresAdmin(path) && !"ADMIN".equals(user.role())) {
            writeError(response, HttpServletResponse.SC_FORBIDDEN, "Administrator role required");
            return false;
        }
        if ("POST".equals(method) && "/api/quizzes".equals(path) && !"CREATOR".equals(user.role())) {
            writeError(response, HttpServletResponse.SC_FORBIDDEN, "Creator role required");
            return false;
        }
        if ("PUT".equals(method) && path.matches("/api/quizzes/\\d+") && !"CREATOR".equals(user.role())) {
            writeError(response, HttpServletResponse.SC_FORBIDDEN, "Creator role required");
            return false;
        }
        if ("DELETE".equals(method) && path.matches("/api/quizzes/\\d+") && !"CREATOR".equals(user.role())) {
            writeError(response, HttpServletResponse.SC_FORBIDDEN, "Creator role required");
            return false;
        }
        if ("POST".equals(method) && "/api/attempts".equals(path) && !"PARTICIPANT".equals(user.role())) {
            writeError(response, HttpServletResponse.SC_FORBIDDEN, "Participant role required");
            return false;
        }
        if ("POST".equals(method) && path.matches("/api/quizzes/\\d+/attempts") && !"PARTICIPANT".equals(user.role())) {
            writeError(response, HttpServletResponse.SC_FORBIDDEN, "Participant role required");
            return false;
        }
        if (path.matches("/api/attempts/\\d+(/answers|/submit)?")
                && !"PARTICIPANT".equals(user.role())) {
            writeError(response, HttpServletResponse.SC_FORBIDDEN, "Participant role required");
            return false;
        }
        if (path.matches("/api/attempts/user/\\d+") && "GET".equals(method)) {
            long requestedUserId = Long.parseLong(path.substring(path.lastIndexOf('/') + 1));
            if (!"ADMIN".equals(user.role()) && (!"PARTICIPANT".equals(user.role()) || requestedUserId != user.id())) {
                writeError(response, HttpServletResponse.SC_FORBIDDEN, "Cannot view another user's results");
                return false;
            }
        }
        return true;
    }

    private boolean requiresAdmin(String path) {
        return "/api/users".equals(path)
                || path.startsWith("/api/admin/")
                || path.matches("/api/quizzes/\\d+/questions/admin")
                || path.matches("/api/quizzes/\\d+/status");
    }

    private void writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        objectMapper.writeValue(response.getWriter(), Map.of("error", message));
    }
}
