package com.smartroute.product.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST/PUT /api/categories. Bean Validation annotations are checked because of @Valid in the controller. */
public record CategoryRequest(
        @NotBlank @Size(min = 2, max = 100) String name,
        @Size(max = 500) String description) {
}
