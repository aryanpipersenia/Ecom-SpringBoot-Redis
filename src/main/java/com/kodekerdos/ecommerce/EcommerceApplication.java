package com.kodekerdos.ecommerce;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the Spring Boot application.
 *
 * <p>{@code @SpringBootApplication} is a shortcut for:
 * <ul>
 *   <li>{@code @Configuration} — this class can define beans,</li>
 *   <li>{@code @EnableAutoConfiguration} — Boot configures Tomcat, JPA, Redis,
 *       Jackson, etc. based on what is on the classpath,</li>
 *   <li>{@code @ComponentScan} — scans this package (and sub-packages) for
 *       {@code @Component}/{@code @Service}/{@code @RestController}/... beans.</li>
 * </ul></p>
 */
@SpringBootApplication
public class EcommerceApplication {

    public static void main(String[] args) {
        SpringApplication.run(EcommerceApplication.class, args);
    }
}
