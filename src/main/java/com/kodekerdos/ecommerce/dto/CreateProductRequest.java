package com.kodekerdos.ecommerce.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

/**
 * Write-side DTO used to create or update a product.
 *
 * <p>Records play nicely with Jakarta Bean Validation: annotate the record
 * components and the {@code @Valid} on the controller method validates the
 * incoming JSON automatically. If validation fails, Spring returns HTTP 400 with
 * the messages below.</p>
 */
@Schema(name = "CreateProductRequest", description = "Payload to create or update a product")
public record CreateProductRequest(

        @Schema(example = "Wireless Mouse", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotBlank(message = "name is required")
        String name,

        @Schema(example = "A comfortable wireless mouse")
        String description,

        @Schema(example = "19.99", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "price is required")
        @Positive(message = "price must be greater than 0")
        BigDecimal price,

        @Schema(example = "100", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "stock is required")
        @PositiveOrZero(message = "stock cannot be negative")
        Integer stock,

        @Schema(example = "1", requiredMode = Schema.RequiredMode.REQUIRED)
        @NotNull(message = "categoryId is required")
        Long categoryId
) {
}
