package com.kodekerdos.ecommerce.dto;

import com.kodekerdos.ecommerce.entity.Product;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Read-side DTO for a product.
 *
 * <p>A Java {@code record} gives us an immutable data carrier with getters,
 * equals/hashCode and toString generated automatically. Records are a perfect
 * fit for DTOs.</p>
 *
 * <p>Why a DTO instead of returning the JPA {@link Product} entity directly?
 * <ul>
 *   <li>Entities are tied to the persistence context and can trigger lazy loads
 *       or serialization errors at response time.</li>
 *   <li>A DTO is a stable, explicit <em>contract</em> for the API (and for what
 *       we store in Redis).</li>
 *   <li>It flattens the relation: we expose {@code categoryId}/{@code categoryName}
 *       instead of a nested Category object.</li>
 * </ul>
 */
@Schema(name = "Product", description = "A product returned by the API")
public record ProductDto(

        Long id,
        String name,
        String description,
        BigDecimal price,
        Integer stock,
        Long categoryId,
        String categoryName,
        Instant createdAt
) {

    /**
     * Static factory that converts an entity into this DTO.
     *
     * <p>Putting the mapping in a single {@code from(...)} method keeps it in one
     * obvious place (and is easy to reuse from services). Note that reading
     * {@code getCategory()} triggers the lazy load, so call this INSIDE a
     * transaction.</p>
     */
    public static ProductDto from(Product product) {
        return new ProductDto(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getPrice(),
                product.getStock(),
                product.getCategory() != null ? product.getCategory().getId() : null,
                product.getCategory() != null ? product.getCategory().getName() : null,
                product.getCreatedAt()
        );
    }
}
