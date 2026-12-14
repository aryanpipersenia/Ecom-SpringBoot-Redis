package com.kodekerdos.ecommerce.controller;

import com.kodekerdos.ecommerce.dto.CreateProductRequest;
import com.kodekerdos.ecommerce.dto.PageResponse;
import com.kodekerdos.ecommerce.dto.ProductDto;
import com.kodekerdos.ecommerce.service.ProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * REST endpoints for products.
 *
 * <p>Notice the controller depends on the {@link ProductService} <em>interface</em>,
 * not on a concrete class. Spring injects whichever implementation is currently
 * enabled — so it stays identical whether caching is on or off.</p>
 *
 * <p>The {@code @Tag}/{@code @Operation} annotations below are only for Swagger UI
 * ({@code http://localhost:8081/swagger-ui/index.html}).</p>
 */
@RestController
@RequestMapping("/api/products")
@Tag(name = "Products", description = "Browse and manage products. Reads go through Redis when the caching service is active.")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/strategy")
    @Operation(summary = "Which service implementation is active? (cache vs no-cache)")
    public Map<String, String> activeStrategy() {
        return Map.of("activeStrategy", productService.strategy());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single product by id",
            description = "First call = CACHE MISS (loads from MySQL). Repeat calls = CACHE HIT (served from Redis). Watch the logs.")
    public ProductDto getById(
            @Parameter(description = "Product id", example = "1") @PathVariable Long id) {
        return productService.getById(id);
    }

    @GetMapping
    @Operation(summary = "List products of a category (paginated)",
            description = "Each (categoryId, page, size) combination is cached separately in Redis.")
    public PageResponse<ProductDto> getByCategory(
            @Parameter(description = "Category id", example = "1") @RequestParam Long categoryId,
            @Parameter(description = "Zero-based page index", example = "0") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size", example = "20") @RequestParam(defaultValue = "20") int size) {
        return productService.getByCategory(categoryId, page, size);
    }

    @GetMapping("/count")
    @Operation(summary = "Total number of products (sanity-check the seed)")
    public Map<String, Long> count() {
        return Map.of("count", productService.count());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a new product")
    public ProductDto create(@Valid @RequestBody CreateProductRequest request) {
        return productService.create(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a product",
            description = "When caching is on, the cached entry for this product is evicted so the next read reloads fresh data.")
    public ProductDto update(@PathVariable Long id, @Valid @RequestBody CreateProductRequest request) {
        return productService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a product")
    public void delete(@PathVariable Long id) {
        productService.delete(id);
    }
}
