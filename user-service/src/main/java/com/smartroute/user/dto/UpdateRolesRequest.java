package com.smartroute.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

/** Body of PUT /api/users/{id}/roles. */
public record UpdateRolesRequest(
        @NotEmpty(message = "must contain at least one role")
        List<@NotBlank(message = "must not be blank") String> roles) {
}
