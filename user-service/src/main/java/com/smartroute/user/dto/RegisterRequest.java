package com.smartroute.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body of POST /api/auth/register. */
public record RegisterRequest(
        @NotBlank(message = "must not be blank")
        @Size(min = 2, max = 100, message = "size must be between 2 and 100")
        String fullName,

        @NotBlank(message = "must not be blank")
        @Email(message = "must be a valid email address")
        @Size(max = 150, message = "size must be at most 150")
        String email,

        @NotBlank(message = "must not be blank")
        @Size(min = 8, max = 72, message = "size must be between 8 and 72")
        @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).*$", message = "must contain at least one letter and one digit")
        String password,

        @Size(max = 20, message = "size must be at most 20")
        String phone) {
}
