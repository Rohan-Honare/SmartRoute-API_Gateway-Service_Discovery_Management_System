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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private JwtTokenService jwtTokenService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, roleRepository, passwordEncoder, jwtTokenService);
    }

    @Test
    void registerStoresLowerCaseEmailHashedPasswordAndUserRole() {
        when(userRepository.existsByEmail("rohan@example.com")).thenReturn(false);
        when(roleRepository.findByName("USER")).thenReturn(Optional.of(new Role("USER")));
        when(passwordEncoder.encode("Passw0rdX")).thenReturn("hashed");
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse response = authService.register(
                new RegisterRequest("Rohan Honare", "  Rohan@Example.com ", "Passw0rdX", "  "));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(captor.capture());
        User saved = captor.getValue();
        assertEquals("rohan@example.com", saved.getEmail());
        assertEquals("hashed", saved.getPasswordHash());
        assertEquals(null, saved.getPhone());
        assertEquals(List.of("USER"), response.roles());
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByEmail("rohan@example.com")).thenReturn(true);

        assertThrows(ConflictException.class, () -> authService.register(
                new RegisterRequest("Rohan Honare", "rohan@example.com", "Passw0rdX", null)));

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    @Test
    void loginReturnsTokenAndUpdatesLastLogin() {
        User user = user(5L, true);
        when(userRepository.findByEmail("rohan@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Passw0rdX", "hashed")).thenReturn(true);
        when(jwtTokenService.issueToken(user)).thenReturn("the-token");
        when(jwtTokenService.getExpiresInSeconds()).thenReturn(3600L);

        LoginResponse response = authService.login(new LoginRequest("Rohan@Example.com", "Passw0rdX"));

        assertEquals("the-token", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(3600L, response.expiresIn());
        assertEquals(5L, response.user().id());
        assertNotNull(user.getLastLoginAt());
    }

    @Test
    void loginWithUnknownEmailIsUnauthorized() {
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        UnauthorizedException ex = assertThrows(UnauthorizedException.class,
                () -> authService.login(new LoginRequest("nobody@example.com", "whatever1")));

        assertEquals("Invalid email or password", ex.getMessage());
    }

    @Test
    void loginWithWrongPasswordIsUnauthorizedWithSameMessage() {
        User user = user(5L, true);
        when(userRepository.findByEmail("rohan@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        UnauthorizedException ex = assertThrows(UnauthorizedException.class,
                () -> authService.login(new LoginRequest("rohan@example.com", "wrong")));

        assertEquals("Invalid email or password", ex.getMessage());
        verify(jwtTokenService, never()).issueToken(any(User.class));
    }

    @Test
    void loginOfDisabledUserIsForbidden() {
        User user = user(5L, false);
        when(userRepository.findByEmail("rohan@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Passw0rdX", "hashed")).thenReturn(true);

        ForbiddenException ex = assertThrows(ForbiddenException.class,
                () -> authService.login(new LoginRequest("rohan@example.com", "Passw0rdX")));

        assertEquals("Account is disabled", ex.getMessage());
    }

    private static User user(Long id, boolean enabled) {
        User user = new User();
        user.setId(id);
        user.setFullName("Rohan Honare");
        user.setEmail("rohan@example.com");
        user.setPasswordHash("hashed");
        user.setEnabled(enabled);
        user.getRoles().add(new Role("USER"));
        return user;
    }
}
