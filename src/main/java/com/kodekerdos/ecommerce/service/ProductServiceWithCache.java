package com.kodekerdos.ecommerce.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.kodekerdos.ecommerce.dto.CreateProductRequest;
import com.kodekerdos.ecommerce.dto.PageResponse;
import com.kodekerdos.ecommerce.dto.ProductDto;
import com.kodekerdos.ecommerce.entity.Category;
import com.kodekerdos.ecommerce.entity.Product;
import com.kodekerdos.ecommerce.repository.CategoryRepository;
import com.kodekerdos.ecommerce.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.Set;

/**
 * =============================================================================
 *  THE "WITH CACHE" IMPLEMENTATION  —  ** THIS ONE IS ACTIVE **
 * =============================================================================
 *
 * <p>Every read first checks Redis; only on a miss does it go to MySQL and then
 * store the result in Redis. This pattern is called <b>cache-aside</b>
 * (a.k.a. lazy loading):</p>
 *
 * <pre>
 *   GET /api/products/1
 *        │
 *        ▼
 *   Redis: "ecom:product:1" exists?
 *        ├── YES → return it                (CACHE HIT, ~1 ms, no DB)
 *        └── NO  → query MySQL, save to Redis with a TTL, return it (CACHE MISS)
 * </pre>
 *
 * <p>We use {@link StringRedisTemplate} (a thin, string-only RedisTemplate the
 * Boot auto-config gives us) plus Jackson to convert our DTOs to/from JSON, so
 * the values stored in Redis are human-readable.</p>
 *
 * <p><b>Prefer the annotation style?</b> Spring's {@code @Cacheable} does exactly
 * the above for you. With {@code @EnableCaching} already enabled (RedisConfig),
 * {@code getById} could be:</p>
 *
 * <pre>{@code
 *   @Cacheable(cacheNames = "products", key = "#id")
 *   @Transactional(readOnly = true)
 *   public ProductDto getById(Long id) { ... only the MySQL code ... }
 * }</pre>
 *
 * <p>We deliberately show the manual version here because it makes the HIT/MISS
 * behaviour (and the keys/TTL) explicit — which is exactly what you want when
 * learning how Redis caching works.</p>
 */
@Service // <-- ACTIVE bean. It is the only ProductService implementation Spring finds.
public class ProductServiceWithCache implements ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductServiceWithCache.class);

    // Redis key naming. A short prefix like "ecom:" namespaces our keys so they
    // never collide with other apps that might share the same Redis instance.
    private static final String PRODUCT_KEY_PREFIX = "ecom:product:";
    private static final String CATEGORY_PAGE_KEY_PREFIX = "ecom:products:category:";

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final StringRedisTemplate redisTemplate;  // the connection to Redis
    private final ObjectMapper objectMapper;          // DTO <-> JSON
    private final Duration ttl;                       // how long a cached entry lives

    public ProductServiceWithCache(ProductRepository productRepository,
                                   CategoryRepository categoryRepository,
                                   StringRedisTemplate redisTemplate,
                                   ObjectMapper objectMapper,
                                   @Value("${app.cache.product-ttl-seconds:300}") long ttlSeconds) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
        this.ttl = Duration.ofSeconds(ttlSeconds);
    }

    /**
     * Read one product, cache-aside style.
     *
     * <p>{@code @Transactional(readOnly = true)} keeps the Hibernate session open
     * while we map the entity to a DTO (needed because the category is lazy).</p>
     */
    @Override
    @Transactional(readOnly = true)
    public ProductDto getById(Long id) {
        String key = PRODUCT_KEY_PREFIX + id; // e.g. "ecom:product:1"

        // STEP 1 — ask Redis.
        String cachedJson = redisTemplate.opsForValue().get(key);
        if (cachedJson != null) {
            log.info("CACHE HIT  -> {} (served from Redis in ~0 ms)", key);
            return readJson(cachedJson, ProductDto.class);
        }

        // STEP 2 — miss: load from MySQL.
        log.info("CACHE MISS -> {} (loading from MySQL)", key);
        long start = System.currentTimeMillis();
        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Product " + id + " not found"));
        ProductDto dto = ProductDto.from(product);
        log.info("Loaded product {} from MySQL in {} ms", id, System.currentTimeMillis() - start);

        // STEP 3 — remember it in Redis for next time, with a TTL so it cannot
        // stay stale forever.
        redisTemplate.opsForValue().set(key, writeJson(dto), ttl);
        return dto;
    }

    /**
     * Paginated read, also cache-aside. Note that the page and size are part of
     * the key — each distinct (category, page, size) combination is cached separately.
     */
    @Override
    @Transactional(readOnly = true)
    public PageResponse<ProductDto> getByCategory(Long categoryId, int page, int size) {
        String key = CATEGORY_PAGE_KEY_PREFIX + categoryId + ":page:" + page + ":size:" + size;

        String cachedJson = redisTemplate.opsForValue().get(key);
        if (cachedJson != null) {
            log.info("CACHE HIT  -> {}", key);
            return readJson(cachedJson, new TypeReference<PageResponse<ProductDto>>() {
            });
        }

        log.info("CACHE MISS -> {} (loading from MySQL)", key);
        Pageable pageable = PageRequest.of(page, size, Sort.by("id"));
        Page<Product> result = productRepository.findByCategoryId(categoryId, pageable);
        PageResponse<ProductDto> response = PageResponse.from(result.map(ProductDto::from));

        redisTemplate.opsForValue().set(key, writeJson(response), ttl);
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
        Product saved = productRepository.save(product);

        // Nothing to invalidate: this id is brand new and was never cached.
        log.info("Created product {} (no cache entry to evict)", saved.getId());
        return ProductDto.from(saved);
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
        Product saved = productRepository.save(product);

        // The cached copy (and any cached pages for that category) is now STALE,
        // so we remove it. The next read will reload fresh data from MySQL.
        evictProduct(id);
        evictCategoryPages(request.categoryId());
        log.info("Updated product {} and evicted its cache entry", id);
        return ProductDto.from(saved);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        // Read first so we know which category's pages to invalidate.
        Long categoryId = productRepository.findById(id)
                .map(p -> p.getCategory().getId())
                .orElse(null);

        productRepository.deleteById(id);
        evictProduct(id);
        if (categoryId != null) {
            evictCategoryPages(categoryId);
        }
        log.info("Deleted product {} and evicted its cache entry", id);
    }

    @Override
    public long count() {
        return productRepository.count();
    }

    @Override
    public String strategy() {
        return "WITH CACHE (ProductServiceWithCache -> Redis)";
    }

    // --------------------------------------------------------------------
    //  Cache helpers
    // --------------------------------------------------------------------

    /** Remove the cached copy of one product. */
    private void evictProduct(Long id) {
        redisTemplate.delete(PRODUCT_KEY_PREFIX + id);
    }

    /**
     * Remove every cached page for a category, because a product change can make
     * them stale.
     *
     * <p>WARNING: {@code KEYS} scans the whole keyspace and is O(N) — fine for a
     * learning project, but use {@code SCAN} (or track keys explicitly) in
     * production.</p>
     */
    private void evictCategoryPages(Long categoryId) {
        Set<String> keys = redisTemplate.keys(CATEGORY_PAGE_KEY_PREFIX + categoryId + ":*");
        if (keys != null && !keys.isEmpty()) {
            redisTemplate.delete(keys);
        }
    }

    /** Serialize any object to a JSON string. */
    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot serialize value to JSON", e);
        }
    }

    /** Deserialize a JSON string into a simple type. */
    private <T> T readJson(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot deserialize JSON", e);
        }
    }

    /** Deserialize a JSON string into a generic type (e.g. PageResponse<ProductDto>). */
    private <T> T readJson(String json, TypeReference<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot deserialize JSON", e);
        }
    }
}
