# 01 — Dependencies explained

Every dependency in [`pom.xml`](../pom.xml) is here for a reason. This document explains
**what each one is, why this project needs it, and what it pulls in transitively.**

Spring Boot's parent POM (`spring-boot-starter-parent`) manages the versions of almost
everything, which is why you see so few `<version>` tags.

---

## The parent POM

```xml
<parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>3.3.5</version>
</parent>
```

- Provides a **curated BOM** so we don't hand-pick versions (no dependency hell).
- Configures Maven plugins sensibly (compiler, surefire for tests, the Spring Boot repackage).
- `spring-boot-starter-parent` → `spring-boot-dependencies` → every managed version.

---

## 1. `spring-boot-starter-web`

**What:** Spring MVC + an embedded **Tomcat** + Jackson (JSON).
**Why here:** gives us `@RestController`, HTTP routing, and JSON serialization for the API.
**Brings in:** `spring-webmvc`, `spring-boot-starter-tomcat`, `spring-boot-starter-json`.

---

## 2. `spring-boot-starter-data-jpa`

**What:** Spring Data JPA + **Hibernate** (the ORM).
**Why here:** our `Product`/`Category` entities and `ProductRepository` (with `findByCategoryId`)
come from this. It also gives us `@Transactional`.
**Brings in:** `hibernate-core`, `spring-data-jpa`, `spring-orm`, `HikariCP` (connection pool).

---

## 3. `com.mysql:mysql-connector-j` (scope `runtime`)

**What:** the **MySQL JDBC driver**.
**Why here:** this is how the JVM physically connects to MySQL. We never reference it in code,
so its scope is `runtime` — it is only needed when the app actually runs.
**Note:** the `rewriteBatchedStatements=true` flag in the JDBC URL makes the driver batch
many inserts into one network round-trip, which is why seeding 50k rows is fast.

---

## 4. `spring-boot-starter-data-redis`

**What:** **Spring Data Redis** + the **Lettuce** client.
**Why here:** this is our connection to Redis. It auto-configures `StringRedisTemplate` and
`RedisTemplate` beans from the `spring.data.redis.*` properties, which
`ProductServiceWithCache` uses.
**Brings in:** `spring-data-redis`, `lettuce-core`.
**Key point:** Lettuce is **thread-safe** and reuses a single shared connection, which is why
you usually don't manage connections yourself.

---

## 5. `spring-boot-starter-cache`

**What:** the **Spring Cache abstraction** (`@EnableCaching`, `@Cacheable`, `@CacheEvict`, ...).
**Why here:** an alternative, declarative way to cache. Combined with our `RedisCacheManager`
bean it makes Redis the cache provider. The project shows the manual `RedisTemplate` approach
in code and documents the `@Cacheable` equivalent, so you learn both.
**Brings in:** `spring-context-support` (the caching machinery).

> The starter-cache abstraction is provider-agnostic: swap Redis for Caffeine/Simple by
> changing one config value, and your `@Cacheable` code stays identical.

---

## 6. `spring-boot-starter-validation`

**What:** Jakarta Bean Validation (Hibernate Validator implementation).
**Why here:** our `CreateProductRequest` record uses `@NotBlank`, `@Positive`, `@NotNull`.
With `@Valid` on the controller method, invalid JSON is rejected automatically with HTTP 400.
**Brings in:** `hibernate-validator`, `jakarta.validation-api`.

---

## 7. `org.springdoc:springdoc-openapi-starter-webmvc-ui` (version 2.6.0)

**What:** **springdoc-openapi** — scans controllers and generates an **OpenAPI 3** spec, then
serves **Swagger UI**.
**Why here:** free, interactive API documentation. This is the modern replacement for the old
`springfox` library (which does not support Spring Boot 3).
**Endpoints it serves:** `/v3/api-docs` (JSON spec) and `/swagger-ui.html` (the UI).
**Note:** the version is set explicitly because springdoc is *not* version-managed by the
Spring Boot BOM. 2.6.x is compatible with Spring Boot 3.3.

---

## 8. `spring-boot-starter-test` (scope `test`)

**What:** JUnit 5, AssertJ, Mockito, Spring Test.
**Why here:** the standard test toolkit. (This project ships without tests so that
`mvnw package` never needs a live MySQL/Redis; add tests as you experiment.)

---

## Dependency tree (simplified)

```
spring-boot-starter-web ──────────► spring-webmvc, jackson, tomcat
spring-boot-starter-data-jpa ─────► spring-data-jpa, hibernate-core, hikari
spring-boot-starter-data-redis ───► spring-data-redis, lettuce-core
spring-boot-starter-cache ────────► spring-context-support
spring-boot-starter-validation ───► hibernate-validator
springdoc-openapi-starter-webmvc-ui ► swagger-ui, swagger-core
mysql-connector-j (runtime) ──────► MySQL JDBC driver
```

## Seeing it for yourself

```powershell
.\mvnw.cmd dependency:tree
```
