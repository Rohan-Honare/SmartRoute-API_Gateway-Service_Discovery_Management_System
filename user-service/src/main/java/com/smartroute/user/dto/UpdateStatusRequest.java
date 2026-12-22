package com.smartroute.user.dto;

import jakarta.validation.constraints.NotNull;

/** Body of PUT /api/users/{id}/status. */
public record UpdateStatusRequest(
        @NotNull(message = "must not be null") Boolean enabled) {
}
