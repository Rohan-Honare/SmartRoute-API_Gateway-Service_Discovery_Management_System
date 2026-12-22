package com.smartroute.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of PUT /api/users/me/password. */
public record ChangePasswordRequest(
        @NotBlank(message = "must not be blank")
        String currentPassword,

        @NotBlank(message = "must not be blank")
        @Size(min = 8, max = 72, message = "size must be between 8 and 72")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).*$", message = "must contain at least one letter and one digit")
        String newPassword) {
}
