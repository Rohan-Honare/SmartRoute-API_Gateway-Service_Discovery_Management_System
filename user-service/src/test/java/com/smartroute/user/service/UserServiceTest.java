package com.smartroute.user.service;

import com.smartroute.user.dto.ChangePasswordRequest;
import com.smartroute.user.dto.UpdateRolesRequest;
import com.smartroute.user.dto.UserResponse;
import com.smartroute.user.entity.Role;
import com.smartroute.user.entity.User;
import com.smartroute.user.exception.BadRequestException;
import com.smartroute.user.exception.ConflictException;
import com.smartroute.user.exception.ResourceNotFoundException;
import com.smartroute.user.repository.RoleRepository;
import com.smartroute.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository, roleRepository, passwordEncoder);
    }

    // ---------------------------------------------------------------- self protection

    @Test
    void adminCannotDisableOwnAccount() {
        assertThrows(BadRequestException.class, () -> userService.updateStatus(1L, false, 1L));
        verifyNoInteractions(userRepository);
    }

    @Test
    void adminCannotDeleteOwnAccount() {
        assertThrows(BadRequestException.class, () -> userService.delete(1L, 1L));
        verifyNoInteractions(userRepository);
    }

    // ---------------------------------------------------------------- last admin rule

    @Test
    void lastAdminCannotBeDisabled() {
        User admin = user(1L, true, "ADMIN", "USER");
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.countByRoles_NameAndEnabled("ADMIN", true)).thenReturn(1L);

        assertThrows(ConflictException.class, () -> userService.updateStatus(1L, false, 2L));
        assertEquals(true, admin.isEnabled());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void lastAdminCannotBeDeleted() {
        User admin = user(1L, true, "ADMIN");
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.countByRoles_NameAndEnabled("ADMIN", true)).thenReturn(1L);

        assertThrows(ConflictException.class, () -> userService.delete(1L, 2L));
        verify(userRepository, never()).delete(any(User.class));
    }

    @Test
    void lastAdminCannotLoseAdminRole() {
        User admin = user(1L, true, "ADMIN", "USER");
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(roleRepository.findByName("USER")).thenReturn(Optional.of(new Role("USER")));
        when(userRepository.countByRoles_NameAndEnabled("ADMIN", true)).thenReturn(1L);

        assertThrows(ConflictException.class,
                () -> userService.updateRoles(1L, new UpdateRolesRequest(List.of("USER"))));
        assertEquals(true, admin.hasRole("ADMIN"));
    }

    @Test
    void adminRoleCanBeRemovedWhenAnotherAdminExists() {
        User admin = user(1L, true, "ADMIN", "USER");
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(roleRepository.findByName("USER")).thenReturn(Optional.of(new Role("USER")));
        when(userRepository.countByRoles_NameAndEnabled("ADMIN", true)).thenReturn(2L);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse response = userService.updateRoles(1L, new UpdateRolesRequest(List.of("USER")));

        assertEquals(List.of("USER"), response.roles());
    }

    @Test
    void adminCanBeDisabledWhenAnotherAdminExists() {
        User admin = user(1L, true, "ADMIN");
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.countByRoles_NameAndEnabled("ADMIN", true)).thenReturn(2L);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse response = userService.updateStatus(1L, false, 9L);

        assertFalse(response.enabled());
    }

    @Test
    void unknownRoleIsRejected() {
        User user = user(4L, true, "USER");
        when(userRepository.findById(4L)).thenReturn(Optional.of(user));
        when(roleRepository.findByName("GHOST")).thenReturn(Optional.empty());

        assertThrows(BadRequestException.class,
                () -> userService.updateRoles(4L, new UpdateRolesRequest(List.of("ghost"))));
    }

    // ---------------------------------------------------------------- password change

    @Test
    void changePasswordWithWrongCurrentPasswordIsRejected() {
        User user = user(4L, true, "USER");
        when(userRepository.findById(4L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "old-hash")).thenReturn(false);

        assertThrows(BadRequestException.class,
                () -> userService.changePassword(4L, new ChangePasswordRequest("wrong", "NewPassw0rd")));

        verify(passwordEncoder, never()).encode(any(CharSequence.class));
        assertEquals("old-hash", user.getPasswordHash());
    }

    @Test
    void changePasswordStoresNewHash() {
        User user = user(4L, true, "USER");
        when(userRepository.findById(4L)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("OldPassw0rd", "old-hash")).thenReturn(true);
        when(passwordEncoder.encode("NewPassw0rd")).thenReturn("new-hash");

        userService.changePassword(4L, new ChangePasswordRequest("OldPassw0rd", "NewPassw0rd"));

        assertEquals("new-hash", user.getPasswordHash());
        verify(userRepository).save(user);
    }

    // ---------------------------------------------------------------- lookups and sorting

    @Test
    void getByIdThrowsWhenMissing() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> userService.getById(99L));
    }

    @Test
    void searchRejectsUnknownSortField() {
        assertThrows(BadRequestException.class,
                () -> userService.search(null, null, null, 0, 20, "passwordHash,asc"));
        verifyNoInteractions(userRepository);
    }

    private static User user(Long id, boolean enabled, String... roleNames) {
        User user = new User();
        user.setId(id);
        user.setFullName("Test User " + id);
        user.setEmail("user" + id + "@example.com");
        user.setPasswordHash("old-hash");
        user.setEnabled(enabled);
        for (String roleName : roleNames) {
            user.getRoles().add(new Role(roleName));
        }
        return user;
    }
}
