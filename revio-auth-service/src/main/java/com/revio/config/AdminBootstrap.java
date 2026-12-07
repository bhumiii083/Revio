package com.revio.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.revio.common.security.ActorType;
import com.revio.entity.Role;
import com.revio.entity.User;
import com.revio.repo.UserRepository;

/**
 * Admin accounts cannot be self-registered. The first admin is created from environment variables
 * (BOOTSTRAP_ADMIN_EMAIL / BOOTSTRAP_ADMIN_PASSWORD) when no admin exists yet.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final String email;
    private final String password;
    private final String name;

    public AdminBootstrap(UserRepository users, PasswordEncoder encoder,
            @Value("${revio.bootstrap.admin-email:}") String email,
            @Value("${revio.bootstrap.admin-password:}") String password,
            @Value("${revio.bootstrap.admin-name:Revio Admin}") String name) {
        this.users = users;
        this.encoder = encoder;
        this.email = email;
        this.password = password;
        this.name = name;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (users.countByRole(Role.ADMIN) > 0) {
            return;
        }
        if (email.isBlank() || password.isBlank()) {
            log.warn("No ADMIN user exists. Set BOOTSTRAP_ADMIN_EMAIL and BOOTSTRAP_ADMIN_PASSWORD to create one.");
            return;
        }
        if (password.length() < 10) {
            log.error("BOOTSTRAP_ADMIN_PASSWORD must be at least 10 characters; admin not created.");
            return;
        }
        String normalized = email.trim().toLowerCase();
        User existing = users.findByEmail(normalized).orElse(null);
        User u = existing != null ? existing : new User();
        u.setName(existing != null ? existing.getName() : name);
        u.setEmail(normalized);
        u.setPassword(encoder.encode(password));
        u.setRole(Role.ADMIN);
        u.setActorType(ActorType.HUMAN);
        u.setEnabled(true);
        users.save(u);
        log.info("Bootstrap admin ready: {}", normalized);
    }
}
