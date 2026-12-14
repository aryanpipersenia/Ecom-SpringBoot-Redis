package com.kodekerdos.ecommerce.service;

import com.kodekerdos.ecommerce.dto.CreateProductRequest;
import com.kodekerdos.ecommerce.dto.PageResponse;
import com.kodekerdos.ecommerce.dto.ProductDto;

/**
 * The contract shared by BOTH implementations:
 *
 * <ul>
 *   <li>{@link ProductServiceWithoutCache} — hits MySQL on every call (DISABLED by default).</li>
 *   <li>{@link ProductServiceWithCache} — same behaviour, but serves reads from Redis (ENABLED by default).</li>
 * </ul>
 *
 * <p>The controllers depend on THIS interface only, so choosing an implementation
 * is just a matter of (un)commenting a single {@code @Service} annotation — no
 * controller changes required.</p>
 */
public interface ProductService {

    /** Get a single product by id. */
    ProductDto getById(Long id);

    /** One page of products that belong to the given category. */
    PageResponse<ProductDto> getByCategory(Long categoryId, int page, int size);

    /** Create a product and return the stored representation. */
    ProductDto create(CreateProductRequest request);

    /** Update an existing product and return the new state. */
    ProductDto update(Long id, CreateProductRequest request);

    /** Delete a product. */
    void delete(Long id);

    /** Total number of products (useful to sanity-check the seed). */
    long count();

    /** Human-readable name of the active strategy, exposed at GET /api/products/strategy. */
    String strategy();
}
