package com.kodekerdos.ecommerce.repository;

import com.kodekerdos.ecommerce.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Spring Data JPA generates the implementation for us at startup — we only
 * declare the interface. Common methods (findAll, count, save, deleteById ...)
 * come for free from {@link JpaRepository}.
 */
public interface CategoryRepository extends JpaRepository<Category, Long> {
}
