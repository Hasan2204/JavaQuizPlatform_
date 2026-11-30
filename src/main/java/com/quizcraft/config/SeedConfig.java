package com.quizcraft.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@Configuration
public class SeedConfig {
    private static final String DEFAULT_ADMIN_EMAIL = "admin@example.com";
    private static final String DEFAULT_ADMIN_PASSWORD = "Admin123!";
    private static final String DEFAULT_CREATOR_EMAIL = "creator@example.com";
    private static final String DEFAULT_CREATOR_PASSWORD = "Creator123!";
    private static final String DEFAULT_PARTICIPANT_EMAIL = "participant@example.com";
    private static final String DEFAULT_PARTICIPANT_PASSWORD = "Participant123!";

    @Bean
    CommandLineRunner seed(JdbcTemplate db, Environment environment) {
        return args -> {
            var encoder = new BCryptPasswordEncoder();
            boolean demoAccountsEnabled = environment.getProperty("QUIZCRAFT_DEMO_ACCOUNTS", Boolean.class, true);
            seedConfiguredUser(db, environment, "QUIZCRAFT_ADMIN", "Admin", "ADMIN",
                    DEFAULT_ADMIN_EMAIL, DEFAULT_ADMIN_PASSWORD, demoAccountsEnabled, encoder);
            seedConfiguredUser(db, environment, "QUIZCRAFT_CREATOR", "Quiz Creator", "CREATOR",
                    DEFAULT_CREATOR_EMAIL, DEFAULT_CREATOR_PASSWORD, demoAccountsEnabled, encoder);
            seedConfiguredUser(db, environment, "QUIZCRAFT_PARTICIPANT", "Participant", "PARTICIPANT",
                    DEFAULT_PARTICIPANT_EMAIL, DEFAULT_PARTICIPANT_PASSWORD, demoAccountsEnabled, encoder);
        };
    }

    private void seedConfiguredUser(
            JdbcTemplate db,
            Environment environment,
            String prefix,
            String defaultName,
            String role,
            String demoEmail,
            String demoPassword,
            boolean demoAccountsEnabled,
            BCryptPasswordEncoder encoder) {
        String email = environment.getProperty(prefix + "_EMAIL");
        String password = environment.getProperty(prefix + "_PASSWORD");
        String name = environment.getProperty(prefix + "_NAME", defaultName);
        boolean usingDemoDefaults = false;

        if (email == null && password == null) {
            if (!demoAccountsEnabled) {
                return;
            }
            email = demoEmail;
            password = demoPassword;
            usingDemoDefaults = true;
        }
        if (email == null || password == null || password.isBlank()) {
            throw new IllegalStateException(prefix + "_EMAIL and " + prefix + "_PASSWORD must be configured together");
        }

        Integer count = db.queryForObject("SELECT COUNT(*) FROM users WHERE email=?", Integer.class, email);
        if (count != null && count == 0) {
            db.update(
                    "INSERT INTO users(name,email,password_hash,role) VALUES(?,?,?,?)",
                    name,
                    email,
                    encoder.encode(password),
                    role);
        } else if (usingDemoDefaults) {
            db.update(
                    "UPDATE users SET name=?,password_hash=?,role=?,active=1 WHERE email=?",
                    name,
                    encoder.encode(password),
                    role,
                    email);
        }
    }
}
