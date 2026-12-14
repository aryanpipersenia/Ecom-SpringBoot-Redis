package com.kodekerdos.ecommerce.service;

import com.kodekerdos.ecommerce.dto.CreateProductRequest;
import com.kodekerdos.ecommerce.dto.PageResponse;
import com.kodekerdos.ecommerce.dto.ProductDto;
import com.kodekerdos.ecommerce.entity.Category;
import com.kodekerdos.ecommerce.entity.Product;
import com.kodekerdos.ecommerce.repository.CategoryRepository;
import com.kodekerdos.ecommerce.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

// NOTE: this import looks "unused" because the @Service annotation below is
// commented out on purpose. It is kept here so that uncommenting the annotation
// is all you need to do to enable this class.
import org.springframework.stereotype.Service;

/**
 * =============================================================================
 *  THE "NO CACHE" IMPLEMENTATION  —  ** DISABLED BY DEFAULT **
 * =============================================================================
 *
 * <p>This is the plain, "normal" version: every call goes straight to MySQL.
 * There is no Redis involved at all. Compare it with
 * {@link ProductServiceWithCache} — same methods, but on every request you will
 * see a database round-trip (note the logged elapsed time).</p>
 *
 * <p>WHY IS IT DISABLED? Spring must be able to pick exactly ONE implementation
 * of {@link ProductService} to inject into the controllers. If both classes were
 * annotated {@code @Service}, startup would fail with
 * {@code NoUniqueBeanDefinitionException}. So exactly one of the two must be
 * commented out.</p>
 *
 * <p><b>How to switch to this version (to see the difference):</b>
 * <ol>
 *   <li>Uncomment the {@code @Service} line right below.</li>
 *   <li>Comment out {@code @Service} in {@link ProductServiceWithCache}.</li>
 *   <li>Restart the app and repeat the same API calls — now every read hits MySQL.</li>
 * </ol>
 * </p>
 */
// >>> UNCOMMENT THE NEXT LINE (and comment @Service in ProductServiceWithCache) TO RUN WITHOUT CACHE <<<
//@Service
public class ProductServiceWithoutCache implements ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductServiceWithoutCache.class);

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;

    public ProductServiceWithoutCache(ProductRepository productRepository,
                                      CategoryRepository categoryRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public ProductDto getById(Long id) {
        long start = System.currentTimeMillis();
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Product " + id + " not found"));
        ProductDto dto = ProductDto.from(product);
        // Notice: NO Redis here. Every call pays the full MySQL cost.
        log.info("NO CACHE: loaded product {} from MySQL in {} ms",
                id, System.currentTimeMillis() - start);
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<ProductDto> getByCategory(Long categoryId, int page, int size) {
        long start = System.currentTimeMillis();
        Pageable pageable = PageRequest.of(page, size, Sort.by("id"));
        Page<Product> result = productRepository.findByCategoryId(categoryId, pageable);
        PageResponse<ProductDto> response = PageResponse.from(result.map(ProductDto::from));
        log.info("NO CACHE: loaded category {} page {} from MySQL in {} ms",
                categoryId, page, System.currentTimeMillis() - start);
        return response;
    }

    @Override
    @Transactional
    public ProductDto create(CreateProductRequest request) {
        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Unknown categoryId " + request.categoryId()));

        Product product = new Product();
        product.setName(request.name());
        product.setDescription(request.description());
        product.setPrice(request.price());
        product.setStock(request.stock());
        product.setCategory(category);
        return ProductDto.from(productRepository.save(product));
    }

    @Override
    @Transactional
    public ProductDto update(Long id, CreateProductRequest request) {
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Product " + id + " not found"));

        Category category = categoryRepository.findById(request.categoryId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "Unknown categoryId " + request.categoryId()));

        product.setName(request.name());
        product.setDescription(request.description());
        product.setPrice(request.price());
        product.setStock(request.stock());
        product.setCategory(category);
        return ProductDto.from(productRepository.save(product));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        productRepository.deleteById(id);
    }

    @Override
    public long count() {
        return productRepository.count();
    }

    @Override
    public String strategy() {
        return "NO CACHE (ProductServiceWithoutCache -> MySQL only)";
    }
}
