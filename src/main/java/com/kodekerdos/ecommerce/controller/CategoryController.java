package com.kodekerdos.ecommerce.controller;

import com.kodekerdos.ecommerce.dto.CategoryDto;
import com.kodekerdos.ecommerce.repository.CategoryRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Simple read-only endpoint to list categories.
 * Useful because the product endpoints need a {@code categoryId}.
 */
@RestController
@RequestMapping("/api/categories")
@Tag(name = "Categories", description = "Read-only list of product categories")
public class CategoryController {

    private final CategoryRepository categoryRepository;

    public CategoryController(CategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @GetMapping
    @Operation(summary = "List all categories")
    public List<CategoryDto> all() {
        return categoryRepository.findAll(Sort.by("id")).stream()
                .map(CategoryDto::from)   // <-- our record's from(...) factory
                .toList();
    }
}
