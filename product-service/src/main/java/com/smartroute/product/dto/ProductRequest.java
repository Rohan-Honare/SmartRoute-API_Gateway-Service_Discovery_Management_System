package com.smartroute.product.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Body of POST/PUT /api/products. Price fits DECIMAL(12,2): at most 10 integer and 2 fraction digits. */
public record ProductRequest(
        @NotBlank @Size(min = 2, max = 150) String name,
        @Size(max = 2000) String description,
        @NotBlank @Size(min = 3, max = 50) String sku,
        @NotNull
        @DecimalMin(value = "0.00", inclusive = false, message = "must be greater than 0")
        @Digits(integer = 10, fraction = 2, message = "must have at most 10 integer and 2 decimal digits")
        BigDecimal price,
        @NotNull @Min(0) Integer stockQuantity,
        @NotNull Long categoryId,
        @Size(max = 500) String imageUrl,
        Boolean active) {
}
