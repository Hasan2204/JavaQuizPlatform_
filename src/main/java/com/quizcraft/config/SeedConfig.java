package com.quizcraft.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

@Configuration
public class SeedConfig {
    @Bean
    CommandLineRunner seed(JdbcTemplate db, Environment environment) {
        return args -> {
            var encoder = new BCryptPasswordEncoder();
            seedConfiguredUser(db, environment, "QUIZCRAFT_ADMIN", "Admin", "ADMIN", encoder);
            seedConfiguredUser(db, environment, "QUIZCRAFT_CREATOR", "Quiz Creator", "CREATOR", encoder);
            seedConfiguredUser(db, environment, "QUIZCRAFT_PARTICIPANT", "Participant", "PARTICIPANT", encoder);
        };
    }

    private void seedConfiguredUser(
            JdbcTemplate db,
            Environment environment,
            String prefix,
            String defaultName,
            String role,
            BCryptPasswordEncoder encoder) {
        String email = environment.getProperty(prefix + "_EMAIL");
        String password = environment.getProperty(prefix + "_PASSWORD");
        String name = environment.getProperty(prefix + "_NAME", defaultName);

        if (email == null && password == null) {
            return;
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
        }
    }
}
