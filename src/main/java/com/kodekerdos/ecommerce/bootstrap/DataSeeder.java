package com.kodekerdos.ecommerce.bootstrap;

import com.kodekerdos.ecommerce.entity.Category;
import com.kodekerdos.ecommerce.repository.CategoryRepository;
import com.kodekerdos.ecommerce.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Seeds the database on startup: a handful of categories and (by default) 50,000
 * products, so there is enough data for the difference between "hit MySQL every
 * time" and "hit Redis" to be obvious.
 *
 * <p>{@link CommandLineRunner} runs once, right after the application context is
 * fully started (so the tables already exist thanks to Hibernate's ddl-auto).</p>
 *
 * <p><b>Why {@link JdbcTemplate} and not {@code repository.saveAll(...)}?</b>
 * Saving 50k entities through JPA one-by-one is slow (entity lifecycle, dirty
 * checking, one INSERT per row). A raw JDBC batch insert skips all of that and,
 * together with {@code rewriteBatchedStatements=true} in the JDBC URL, inserts
 * thousands of rows per round-trip — 50k rows land in a few seconds.</p>
 *
 * <p>The seeder is idempotent: it only tops up the table to the target count and
 * does nothing if the data is already there.</p>
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private static final String[] ADJECTIVES = {
            "Wireless", "Portable", "Premium", "Compact", "Ergonomic", "Smart",
            "Ultra", "Eco", "Pro", "Classic", "Mini", "Advanced"
    };
    private static final String[] NOUNS = {
            "Mouse", "Keyboard", "Headphones", "Speaker", "Charger", "Backpack",
            "Notebook", "Lamp", "Bottle", "Sneakers", "Watch", "Camera"
    };

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final JdbcTemplate jdbcTemplate;

    @Value("${app.seed.enabled:true}")
    private boolean seedEnabled;

    @Value("${app.seed.product-count:50000}")
    private int targetProductCount;

    public DataSeeder(CategoryRepository categoryRepository,
                      ProductRepository productRepository,
                      JdbcTemplate jdbcTemplate) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(String... args) {
        if (!seedEnabled) {
            log.info("Seeding is disabled (app.seed.enabled=false).");
            return;
        }

        // 1) Categories (only if the table is empty).
        if (categoryRepository.count() == 0) {
            seedCategories();
        }
        List<Long> categoryIds = categoryRepository.findAll().stream()
                .map(Category::getId)
                .toList();

        // 2) Products — top up to the target count.
        long existing = productRepository.count();
        if (existing >= targetProductCount) {
            log.info("products table already has {} rows (target {}). Skipping product seed.",
                    existing, targetProductCount);
            return;
        }

        long toInsert = targetProductCount - existing;
        log.info("Seeding {} products (this uses fast JDBC batching)...", toInsert);
        long start = System.currentTimeMillis();
        seedProducts(toInsert, categoryIds);
        long elapsed = System.currentTimeMillis() - start;
        log.info("Done: inserted {} products in {} ms. Total products = {}",
                toInsert, elapsed, productRepository.count());
    }

    private void seedCategories() {
        List<Category> categories = List.of(
                new Category("Electronics"),
                new Category("Books"),
                new Category("Home & Kitchen"),
                new Category("Toys & Games"),
                new Category("Sports & Outdoors"),
                new Category("Fashion"),
                new Category("Beauty"),
                new Category("Grocery"),
                new Category("Automotive"),
                new Category("Office")
        );
        categoryRepository.saveAll(categories);
        log.info("Inserted {} categories.", categories.size());
    }

    private void seedProducts(long count, List<Long> categoryIds) {
        final String sql = """
                INSERT INTO products (name, description, price, stock, category_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?)
                """;
        final int batchSize = 1000;

        // Fixed seed => the generated data is reproducible across runs.
        Random random = new Random(42);
        Instant now = Instant.now();
        Timestamp createdAt = Timestamp.from(now);

        for (long offset = 0; offset < count; offset += batchSize) {
            int currentBatch = (int) Math.min(batchSize, count - offset);
            List<Object[]> rows = new ArrayList<>(currentBatch);

            for (int i = 0; i < currentBatch; i++) {
                long index = offset + i + 1; // 1-based product number
                String name = "Product #" + index + " "
                        + ADJECTIVES[random.nextInt(ADJECTIVES.length)] + " "
                        + NOUNS[random.nextInt(NOUNS.length)];
                String description = "Auto-generated description for " + name + ".";
                BigDecimal price = BigDecimal.valueOf(5 + random.nextInt(50_000))
                        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP); // 0.05 .. 500.00
                int stock = 1 + random.nextInt(500);
                Long categoryId = categoryIds.get(random.nextInt(categoryIds.size()));

                rows.add(new Object[]{name, description, price, stock, categoryId, createdAt});
            }

            jdbcTemplate.batchUpdate(sql, rows);
        }
    }
}
