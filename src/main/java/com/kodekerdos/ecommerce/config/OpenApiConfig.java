package com.kodekerdos.ecommerce.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI / Swagger metadata.
 *
 * <p>springdoc-openapi automatically scans our controllers and builds the API
 * description. This bean only customises the title/description shown at the top
 * of Swagger UI.</p>
 *
 * <p>After starting the app:
 * <ul>
 *   <li>Swagger UI: {@code http://localhost:8080/swagger-ui.html}</li>
 *   <li>Raw OpenAPI JSON: {@code http://localhost:8080/v3/api-docs}</li>
 * </ul></p>
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI ecommerceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Redis E-commerce Basics API")
                        .version("1.0.0")
                        .description("""
                                A small e-commerce backend used to learn Redis caching.

                                * Products are read from MySQL, optionally cached in Redis.
                                * GET /api/products/strategy tells you which service implementation
                                  is currently active (with or without cache).
                                * Repeat a GET /api/products/{id} call and watch the logs:
                                  the first call is a CACHE MISS, the next ones are CACHE HITs.
                                """)
                        .contact(new Contact().name("KODEKERDOS"))
                        .license(new License().name("MIT")));
    }
}
