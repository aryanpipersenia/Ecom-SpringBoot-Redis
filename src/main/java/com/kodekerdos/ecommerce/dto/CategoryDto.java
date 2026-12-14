package com.kodekerdos.ecommerce.dto;

import com.kodekerdos.ecommerce.entity.Category;
import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Read-side DTO for a category. Same idea as {@link ProductDto}: a record plus a
 * {@code from(...)} mapping factory.
 */
@Schema(name = "Category", description = "A product category")
public record CategoryDto(Long id, String name) {

    public static CategoryDto from(Category category) {
        return new CategoryDto(category.getId(), category.getName());
    }
}
