package com.quizcraft.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.quizcraft.config.ApiSessionInterceptor;
import com.quizcraft.model.Models.LoginRequest;
import com.quizcraft.model.Models.LoginResponse;
import com.quizcraft.model.Models.User;
import com.quizcraft.repository.AttemptRepository;
import com.quizcraft.repository.QuizRepository;
import com.quizcraft.repository.UserRepository;
import com.quizcraft.service.AuthService;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.jdbc.core.JdbcTemplate;

class ApiControllerSessionTest {
    @Test
    void successfulLoginCreatesSessionWithSafeUserIdentity() {
        var user = new User(8, "Test Admin", "admin@example.test", "ADMIN");
        var controller = controller(new LoginResponse(true, "Login successful", user));
        var request = new MockHttpServletRequest();

        controller.login(new LoginRequest("admin@example.test", "test-only-password"), request);

        assertEquals(user, request.getSession(false).getAttribute(ApiSessionInterceptor.USER_SESSION_ATTRIBUTE));
    }

    @Test
    void failedLoginDoesNotCreateSession() {
        var controller = controller(new LoginResponse(false, "Invalid email or password", null));
        var request = new MockHttpServletRequest();

        controller.login(new LoginRequest("admin@example.test", "wrong-password"), request);

        assertTrue(request.getSession(false) == null);
    }

    @Test
    void logoutInvalidatesSession() {
        var controller = controller(new LoginResponse(false, "Invalid email or password", null));
        var request = new MockHttpServletRequest();
        var session = new MockHttpSession();
        session.setAttribute(ApiSessionInterceptor.USER_SESSION_ATTRIBUTE, new User(8, "Test Admin", "admin@example.test", "ADMIN"));
        request.setSession(session);

        assertTrue(controller.logout(request).get("success"));
        assertTrue(session.isInvalid());
        assertFalse(request.getSession(false) == session);
    }

    private ApiController controller(LoginResponse response) {
        var auth = new StubAuthService(response);
        return new ApiController(auth, new UserRepository(null), new QuizRepository(null), new AttemptRepository(null));
    }

    private static final class StubAuthService extends AuthService {
        private final LoginResponse response;

        private StubAuthService(LoginResponse response) {
            super(new UserRepository(null));
            this.response = response;
        }

        @Override
        public LoginResponse login(String email, String password) {
            return response;
        }
    }
}
