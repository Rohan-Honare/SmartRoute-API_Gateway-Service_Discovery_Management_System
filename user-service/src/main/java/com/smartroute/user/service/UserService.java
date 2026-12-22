package com.smartroute.user.service;

import com.smartroute.user.dto.ChangePasswordRequest;
import com.smartroute.user.dto.PageResponse;
import com.smartroute.user.dto.UpdateProfileRequest;
import com.smartroute.user.dto.UpdateRolesRequest;
import com.smartroute.user.dto.UserResponse;
import com.smartroute.user.entity.Role;
import com.smartroute.user.entity.User;
import com.smartroute.user.exception.BadRequestException;
import com.smartroute.user.exception.ConflictException;
import com.smartroute.user.exception.ResourceNotFoundException;
import com.smartroute.user.repository.RoleRepository;
import com.smartroute.user.repository.UserRepository;
import com.smartroute.user.repository.UserSpecifications;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Profile management for the logged-in user and administration of all users.
 * Business rules enforced here: the last enabled ADMIN can never lose the role, be disabled or be
 * deleted (409), and an admin cannot disable or delete their own account (400).
 */
@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    /** Only these fields may be used in ?sort=. Anything else returns 400. */
    private static final Set<String> SORTABLE_FIELDS = Set.of("id", "fullName", "email", "createdAt");
    private static final int MAX_PAGE_SIZE = 100;

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository,
                       RoleRepository roleRepository,
                       PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    // ------------------------------------------------------------------ own profile

    @Transactional(readOnly = true)
    public UserResponse getProfile(Long userId) {
        return UserResponse.from(findUser(userId));
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = findUser(userId);
        user.setFullName(request.fullName().trim());
        user.setPhone(request.phone() == null || request.phone().isBlank() ? null : request.phone().trim());
        User saved = userRepository.save(user);
        log.info("User id={} updated their profile", userId);
        return UserResponse.from(saved);
    }

    @Transactional
    public void changePassword(Long userId, ChangePasswordRequest request) {
        User user = findUser(userId);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        log.info("User id={} changed their password", userId);
    }

    // ------------------------------------------------------------------ admin operations

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> search(String search, String role, Boolean enabled,
                                             int page, int size, String sort) {
        if (page < 0) {
            throw new BadRequestException("page must be 0 or greater");
        }
        if (size < 1) {
            throw new BadRequestException("size must be 1 or greater");
        }
        Pageable pageable = PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE), parseSort(sort));
        Specification<User> specification = UserSpecifications.filter(search, role, enabled);
        Page<User> result = userRepository.findAll(specification, pageable);
        return PageResponse.from(result.map(UserResponse::from));
    }

    @Transactional(readOnly = true)
    public UserResponse getById(Long id) {
        return UserResponse.from(findUser(id));
    }

    @Transactional
    public UserResponse updateRoles(Long id, UpdateRolesRequest request) {
        User user = findUser(id);
        Set<Role> newRoles = resolveRoles(request.roles());

        boolean losesAdmin = user.hasRole(Role.ADMIN) && newRoles.stream().noneMatch(r -> Role.ADMIN.equals(r.getName()));
        if (losesAdmin) {
            assertNotLastAdmin(user, "Cannot remove the ADMIN role from the last remaining administrator");
        }

        user.getRoles().clear();
        user.getRoles().addAll(newRoles);
        User saved = userRepository.save(user);
        log.info("Roles of user id={} changed to {}", id, request.roles());
        return UserResponse.from(saved);
    }

    @Transactional
    public UserResponse updateStatus(Long id, boolean enabled, Long actingUserId) {
        if (!enabled && Objects.equals(id, actingUserId)) {
            throw new BadRequestException("You cannot disable your own account");
        }
        User user = findUser(id);
        if (!enabled && user.isEnabled()) {
            assertNotLastAdmin(user, "Cannot disable the last remaining administrator");
        }
        user.setEnabled(enabled);
        User saved = userRepository.save(user);
        log.info("User id={} {} by user id={}", id, enabled ? "enabled" : "disabled", actingUserId);
        return UserResponse.from(saved);
    }

    @Transactional
    public void delete(Long id, Long actingUserId) {
        if (Objects.equals(id, actingUserId)) {
            throw new BadRequestException("You cannot delete your own account");
        }
        User user = findUser(id);
        assertNotLastAdmin(user, "Cannot delete the last remaining administrator");
        userRepository.delete(user);
        log.info("User id={} deleted by user id={}", id, actingUserId);
    }

    @Transactional(readOnly = true)
    public List<String> listRoleNames() {
        return roleRepository.findAll().stream().map(Role::getName).sorted().toList();
    }

    // ------------------------------------------------------------------ helpers

    private User findUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + id));
    }

    /** Throws 409 if the user is an enabled ADMIN and the only enabled ADMIN left. */
    private void assertNotLastAdmin(User user, String message) {
        if (user.hasRole(Role.ADMIN) && user.isEnabled()
                && userRepository.countByRoles_NameAndEnabled(Role.ADMIN, true) <= 1) {
            throw new ConflictException(message);
        }
    }

    private Set<Role> resolveRoles(List<String> names) {
        Set<Role> roles = new LinkedHashSet<>();
        for (String raw : names) {
            String name = raw.trim().toUpperCase(Locale.ROOT);
            Role role = roleRepository.findByName(name)
                    .orElseThrow(() -> new BadRequestException("Unknown role: " + raw));
            roles.add(role);
        }
        return roles;
    }

    /** Parses "field,direction" and checks the field against the whitelist. */
    private Sort parseSort(String sort) {
        String value = sort == null || sort.isBlank() ? "createdAt,desc" : sort;
        String[] parts = value.split(",");
        String field = parts[0].trim();
        if (!SORTABLE_FIELDS.contains(field)) {
            throw new BadRequestException("Unsupported sort field '" + field + "'. Allowed: id, fullName, email, createdAt");
        }
        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length > 1) {
            String dir = parts[1].trim().toLowerCase(Locale.ROOT);
            if (dir.equals("desc")) {
                direction = Sort.Direction.DESC;
            } else if (!dir.equals("asc")) {
                throw new BadRequestException("Sort direction must be 'asc' or 'desc'");
            }
        }
        Sort primary = Sort.by(direction, field);
        // secondary key keeps paging stable when many rows share the same value
        return field.equals("id") ? primary : primary.and(Sort.by(Sort.Direction.ASC, "id"));
    }
}
