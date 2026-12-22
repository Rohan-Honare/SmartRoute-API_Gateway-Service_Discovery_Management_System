package com.smartroute.user.config;

import com.smartroute.user.entity.Role;
import com.smartroute.user.entity.User;
import com.smartroute.user.repository.RoleRepository;
import com.smartroute.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

/**
 * Runs once at startup (CommandLineRunner): makes sure the roles USER and ADMIN exist and, when no
 * administrator exists yet, creates the first one from ADMIN_EMAIL / ADMIN_PASSWORD / ADMIN_NAME.
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;
    private final String adminName;

    public DataInitializer(RoleRepository roleRepository,
                           UserRepository userRepository,
                           PasswordEncoder passwordEncoder,
                           @Value("${app.admin.email:}") String adminEmail,
                           @Value("${app.admin.password:}") String adminPassword,
                           @Value("${app.admin.name:Administrator}") String adminName) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.adminName = adminName;
    }

    @Override
    @Transactional
    public void run(String... args) {
        for (String roleName : List.of(Role.USER, Role.ADMIN)) {
            if (roleRepository.findByName(roleName).isEmpty()) {
                roleRepository.save(new Role(roleName));
                log.info("Created role {}", roleName);
            }
        }
        seedAdmin();
    }

    private void seedAdmin() {
        if (userRepository.existsByRoles_Name(Role.ADMIN)) {
            log.info("An administrator already exists, skipping admin seeding");
            return;
        }
        if (adminEmail == null || adminEmail.isBlank() || adminPassword == null || adminPassword.isBlank()) {
            log.warn("No ADMIN user exists and ADMIN_EMAIL / ADMIN_PASSWORD are not set: no administrator was seeded. "
                    + "Set both variables and restart to create the first administrator.");
            return;
        }
        if (adminPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            log.warn("ADMIN_PASSWORD is longer than 72 bytes (BCrypt limit): no administrator was seeded");
            return;
        }
        String email = adminEmail.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            log.warn("A user with the configured ADMIN_EMAIL already exists but is not an administrator: "
                    + "no administrator was seeded");
            return;
        }

        Role adminRole = roleRepository.findByName(Role.ADMIN).orElseThrow();
        Role userRole = roleRepository.findByName(Role.USER).orElseThrow();

        User admin = new User();
        admin.setFullName(adminName == null || adminName.isBlank() ? "Administrator" : adminName.trim());
        admin.setEmail(email);
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setEnabled(true);
        admin.getRoles().add(adminRole);
        admin.getRoles().add(userRole);
        User saved = userRepository.save(admin);
        log.info("Seeded first administrator with id {}", saved.getId());
    }
}
