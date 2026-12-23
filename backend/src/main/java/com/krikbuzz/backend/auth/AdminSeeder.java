package com.krikbuzz.backend.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** On startup, creates the admin user from env vars if it does not exist yet. */
@Component
public class AdminSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminSeeder.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String email;
    private final String password;

    public AdminSeeder(UserRepository users, PasswordEncoder encoder,
                       @Value("${app.admin.email:}") String email,
                       @Value("${app.admin.password:}") String password) {
        this.users = users;
        this.encoder = encoder;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        // Not set (for example in unit tests): do nothing, and never touch the database.
        if (email.isBlank() || password.isBlank()) {
            log.info("ADMIN_EMAIL / ADMIN_PASSWORD not set, skipping admin seed");
            return;
        }
        String normalized = email.trim().toLowerCase();
        if (users.findByEmail(normalized).isPresent()) {
            log.info("Admin user already exists");
            return;
        }
        try {
            users.insert(normalized, "Admin", encoder.encode(password), "admin");
            log.info("Admin user created");
        } catch (DuplicateKeyException e) {
            // Another instance created it a moment ago. That is fine.
            log.info("Admin user already exists");
        }
    }
}