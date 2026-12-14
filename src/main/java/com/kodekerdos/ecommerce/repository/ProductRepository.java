package com.kodekerdos.ecommerce.repository;

import com.kodekerdos.ecommerce.entity.Product;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Data access for {@link Product}. Spring Data implements this interface for us.
 */
public interface ProductRepository extends JpaRepository<Product, Long> {

    /**
     * Returns one page of products that belong to a category.
     *
     * <p>The method name alone ("findByCategoryId") is enough — Spring Data
     * derives the query from it. We add {@link EntityGraph} so Hibernate fetches
     * the related Category in the SAME SQL query (a JOIN). Without it we would
     * hit the classic "N+1" problem: 1 query for the page + 1 extra query per row
     * to load each row's category (because we read categoryName when mapping to a DTO).</p>
     */
    @EntityGraph(attributePaths = "category")
    Page<Product> findByCategoryId(Long categoryId, Pageable pageable);
}
