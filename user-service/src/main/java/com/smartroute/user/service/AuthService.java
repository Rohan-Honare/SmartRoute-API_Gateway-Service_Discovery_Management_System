package com.smartroute.user.service;

import com.smartroute.user.dto.LoginRequest;
import com.smartroute.user.dto.LoginResponse;
import com.smartroute.user.dto.RegisterRequest;
import com.smartroute.user.dto.UserResponse;
import com.smartroute.user.entity.Role;
import com.smartroute.user.entity.User;
import com.smartroute.user.exception.ConflictException;
import com.smartroute.user.exception.ForbiddenException;
import com.smartroute.user.exception.UnauthorizedException;
import com.smartroute.user.repository.RoleRepository;
import com.smartroute.user.repository.UserRepository;
import com.smartroute.user.security.JwtTokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Locale;

/** Registration and login. Emails are normalised to lower case; passwords are never logged. */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;

    public AuthService(UserRepository userRepository,
                       RoleRepository roleRepository,
                       PasswordEncoder passwordEncoder,
                       JwtTokenService jwtTokenService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("Email is already registered");
        }
        Role userRole = roleRepository.findByName(Role.USER)
                .orElseThrow(() -> new IllegalStateException("Role USER is missing; it is seeded on startup"));

        User user = new User();
        user.setFullName(request.fullName().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setPhone(blankToNull(request.phone()));
        user.setEnabled(true);
        user.getRoles().add(userRole);

        try {
            User saved = userRepository.saveAndFlush(user);
            log.info("Registered new user id={}", saved.getId());
            return UserResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            // Two simultaneous registrations with the same email: the unique index decides.
            throw new ConflictException("Email is already registered");
        }
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        // Same message for unknown email and wrong password so attackers cannot probe for accounts.
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new UnauthorizedException("Invalid email or password"));
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            log.warn("Failed login attempt for user id={}", user.getId());
            throw new UnauthorizedException("Invalid email or password");
        }
        if (!user.isEnabled()) {
            log.warn("Login refused for disabled user id={}", user.getId());
            throw new ForbiddenException("Account is disabled");
        }

        user.setLastLoginAt(Instant.now());
        userRepository.save(user);

        String token = jwtTokenService.issueToken(user);
        log.info("User id={} logged in", user.getId());
        return LoginResponse.bearer(token, jwtTokenService.getExpiresInSeconds(), UserResponse.from(user));
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
