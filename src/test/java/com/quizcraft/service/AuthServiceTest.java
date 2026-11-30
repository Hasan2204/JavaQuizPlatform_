package com.quizcraft.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import com.quizcraft.model.Models.User;
import com.quizcraft.repository.UserRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class AuthServiceTest {
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @Test
    void acceptsValidCredentialsAndDoesNotReturnPasswordData() {
        var users = new StubUserRepository(Map.of(
                "id", 7L,
                "name", "Test Learner",
                "email", "learner@example.test",
                "role", "PARTICIPANT",
                "password_hash", encoder.encode("test-only-password")));

        var result = new AuthService(users).login("learner@example.test", "test-only-password");

        assertTrue(result.success());
        assertEquals(new User(7L, "Test Learner", "learner@example.test", "PARTICIPANT"), result.user());
        assertEquals("learner@example.test", users.lastEmail);
    }

    @Test
    void rejectsInvalidAndMissingCredentials() {
        var users = new StubUserRepository(Map.of(
                "id", 7L,
                "name", "Test Learner",
                "email", "learner@example.test",
                "role", "PARTICIPANT",
                "password_hash", encoder.encode("test-only-password")));
        var auth = new AuthService(users);

        var invalidPassword = auth.login("learner@example.test", "wrong-password");
        var missingPassword = auth.login("learner@example.test", null);

        assertFalse(invalidPassword.success());
        assertNull(invalidPassword.user());
        assertFalse(missingPassword.success());
        assertNull(missingPassword.user());
    }

    private static final class StubUserRepository extends UserRepository {
        private final Map<String, Object> row;
        private String lastEmail;

        private StubUserRepository(Map<String, Object> row) {
            super((JdbcTemplate) null);
            this.row = row;
        }

        @Override
        public Map<String, Object> auth(String email) {
            lastEmail = email;
            return "learner@example.test".equals(email) ? row : null;
        }
    }
}
