package com.quizcraft.service;

import com.quizcraft.model.Models.LoginResponse;
import com.quizcraft.model.Models.User;
import com.quizcraft.repository.UserRepository;
import java.util.Map;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final UserRepository users;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public AuthService(UserRepository users) {
        this.users = users;
    }

    public LoginResponse login(String email, String password) {
        if (email == null || email.isBlank() || password == null || password.isEmpty()) {
            return invalidLogin();
        }
        Map<String, Object> userRow = users.auth(email.trim());
        if (userRow == null || !encoder.matches(password, (String) userRow.get("password_hash"))) {
            return invalidLogin();
        }
        User user = new User(
                ((Number) userRow.get("id")).longValue(),
                (String) userRow.get("name"),
                (String) userRow.get("email"),
                (String) userRow.get("role"));
        return new LoginResponse(true, "Login successful", user);
    }

    private LoginResponse invalidLogin() {
        return new LoginResponse(false, "Invalid email or password", null);
    }
}
