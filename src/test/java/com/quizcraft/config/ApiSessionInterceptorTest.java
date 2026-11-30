package com.quizcraft.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizcraft.model.Models.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

class ApiSessionInterceptorTest {
    private ApiSessionInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new ApiSessionInterceptor(new ObjectMapper());
    }

    @Test
    void unauthenticatedApiRequestReturns401() throws Exception {
        var request = request("GET", "/api/admin/stats", null);
        var response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
    }

    @Test
    void participantCannotViewAdminUsers() throws Exception {
        var request = request("GET", "/api/users", new User(3, "Learner", "learner@example.test", "PARTICIPANT"));
        var response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(403, response.getStatus());
    }

    @Test
    void creatorCannotApproveQuiz() throws Exception {
        var request = request("PUT", "/api/quizzes/9/status", new User(2, "Creator", "creator@example.test", "CREATOR"));
        var response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(403, response.getStatus());
    }

    @Test
    void participantCannotCreateQuiz() throws Exception {
        var request = request("POST", "/api/quizzes", new User(3, "Learner", "learner@example.test", "PARTICIPANT"));
        var response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(403, response.getStatus());
    }

    @Test
    void creatorMayUpdateQuiz() throws Exception {
        var request = request("PUT", "/api/quizzes/9", new User(2, "Creator", "creator@example.test", "CREATOR"));

        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), new Object()));
    }

    @Test
    void participantCannotUpdateQuiz() throws Exception {
        var request = request("PUT", "/api/quizzes/9", new User(3, "Learner", "learner@example.test", "PARTICIPANT"));
        var response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(403, response.getStatus());
    }

    @Test
    void creatorCannotSubmitParticipantAttempt() throws Exception {
        var request = request("POST", "/api/attempts", new User(2, "Creator", "creator@example.test", "CREATOR"));
        var response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(403, response.getStatus());
    }

    @Test
    void participantMayReadOwnResultsButNotAnotherUsers() throws Exception {
        var ownRequest = request("GET", "/api/attempts/user/3", new User(3, "Learner", "learner@example.test", "PARTICIPANT"));
        var otherRequest = request("GET", "/api/attempts/user/4", new User(3, "Learner", "learner@example.test", "PARTICIPANT"));

        assertTrue(interceptor.preHandle(ownRequest, new MockHttpServletResponse(), new Object()));
        var response = new MockHttpServletResponse();
        assertFalse(interceptor.preHandle(otherRequest, response, new Object()));
        assertEquals(403, response.getStatus());
    }

    private MockHttpServletRequest request(String method, String path, User user) {
        var request = new MockHttpServletRequest(method, path);
        if (user != null) {
            var session = new MockHttpSession();
            session.setAttribute(ApiSessionInterceptor.USER_SESSION_ATTRIBUTE, user);
            request.setSession(session);
        }
        return request;
    }
}
