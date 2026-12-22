package com.smartroute.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of PUT /api/users/me. */
public record UpdateProfileRequest(
        @NotBlank(message = "must not be blank")
        @Size(min = 2, max = 100, message = "size must be between 2 and 100")
        String fullName,

        @Size(max = 20, message = "size must be at most 20")
        String phone) {
}
