package com.smartroute.user.dto;

import com.smartroute.user.entity.Role;
import com.smartroute.user.entity.User;

import java.time.Instant;
import java.util.List;

/** Public view of a user. Never contains the password hash. */
public record UserResponse(
        Long id,
        String fullName,
        String email,
        String phone,
        List<String> roles,
        boolean enabled,
        Instant createdAt,
        Instant updatedAt,
        Instant lastLoginAt) {

    public static UserResponse from(User user) {
        List<String> roleNames = user.getRoles().stream().map(Role::getName).sorted().toList();
        return new UserResponse(
                user.getId(),
                user.getFullName(),
                user.getEmail(),
                user.getPhone(),
                roleNames,
                user.isEnabled(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                user.getLastLoginAt());
    }
}
