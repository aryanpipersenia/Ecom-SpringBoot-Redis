# Redis E-commerce Basics (Spring Boot + MySQL + Redis)

A tiny e-commerce backend built **for learning Redis caching**. It seeds **50,000 products**
into MySQL, then exposes the same read endpoints through **two interchangeable service
implementations** — one that always hits the database and one that caches in Redis — so you
can *see and measure* the difference.

> Goal of this repo: understand **what Redis is, how caching works, and why it matters** —
> not to be a production e-commerce system.

---

## Table of contents

1. [Swagger UI (snapshot)](#1-swagger-ui-snapshot)
2. [What this project demonstrates](#2-what-this-project-demonstrates)
3. [Tech stack](#3-tech-stack)
4. [How the pieces fit together](#4-how-the-pieces-fit-together)
5. [How each part works (file by file)](#5-how-each-part-works-file-by-file)
6. [Project structure](#6-project-structure)
7. [Prerequisites](#7-prerequisites)
8. [Quick start](#8-quick-start)
9. [Watch the cache work (the whole point)](#9-watch-the-cache-work-the-whole-point)
10. [Measured results](#10-measured-results)
11. [Switch to the "no cache" version](#11-switch-to-the-no-cache-version)
12. [MySQL + Redis setup](#12-mysql--redis-setup)
13. [Endpoints at a glance](#13-endpoints-at-a-glance)
14. [Documentation index](#14-documentation-index)
15. [Troubleshooting](#15-troubleshooting)

---

## 1. Swagger UI (snapshot)

The API is fully documented with **springdoc-openapi**. Below is the live Swagger UI
(`http://localhost:8081/swagger-ui/index.html`) listing every endpoint and schema:

![Swagger UI](docs/images/swagger-ui.png)

Every endpoint has a summary and description, and the request/response models (`Product`,
`Category`, `CreateProductRequest`, `PageResponseProduct`) are shown as **Schemas** at the
bottom. You can click **Try it out** to send real requests from the browser.

- Swagger UI → <http://localhost:8081/swagger-ui/index.html>
- Raw OpenAPI 3 JSON → <http://localhost:8081/v3/api-docs>
- Full API reference → [docs/03-api-and-swagger.md](docs/03-api-and-swagger.md)

---

## 2. What this project demonstrates

| Concept | Where to look |
|---|---|
| What a cache is and the **cache-aside** pattern | [docs/02-how-redis-caching-works.md](docs/02-how-redis-caching-works.md) |
| How Spring Boot talks to Redis (`StringRedisTemplate`) | [ProductServiceWithCache.java](src/main/java/com/kodekerdos/ecommerce/service/ProductServiceWithCache.java) |
| Cache **keys**, **TTL**, and **eviction** (invalidating stale data) | same file, `evict...` methods |
| The same code **without** caching, to compare | [ProductServiceWithoutCache.java](src/main/java/com/kodekerdos/ecommerce/service/ProductServiceWithoutCache.java) |
| Why each dependency exists | [docs/01-dependencies.md](docs/01-dependencies.md) |
| DTOs as Java records with a `from(...)` factory | [ProductDto.java](src/main/java/com/kodekerdos/ecommerce/dto/ProductDto.java) |
| REST API + Swagger UI | [docs/03-api-and-swagger.md](docs/03-api-and-swagger.md) |
| Seeding 50,000 rows fast with JDBC batching | [DataSeeder.java](src/main/java/com/kodekerdos/ecommerce/bootstrap/DataSeeder.java) |

---

## 3. Tech stack

- **Java 17**, **Spring Boot 3.3.5** (build tool: **Maven**, via the included wrapper `mvnw`)
- **MySQL 8** — the primary database (the "source of truth") — *your local instance*
- **Redis 7** — the cache — *running in Docker*
- **Spring Data JPA / Hibernate** — persistence
- **springdoc-openapi** — Swagger UI + OpenAPI 3 docs

---

## 4. How the pieces fit together

```
        HTTP request                      1. look in cache first
 Client ─────────────► Controller ──────► Redis  ── hit ─► return JSON (fast)
                          │                 ▲
                          │                 │ 3. store result (with a TTL)
                          ▼                 │
                      ProductService ───► 2. on MISS, query the DB
                      (interface)              │
                          │                    ▼
                          └──────────────► MySQL  (50,000 products = source of truth)
```

Two implementations of `ProductService` exist. Only **one is an active Spring bean** at a time
(that is why one has its `@Service` annotation commented out):

- `ProductServiceWithCache` → **active by default** (uses Redis)
- `ProductServiceWithoutCache` → disabled (plain MySQL)

The controller depends on the **interface**, so the API stays identical no matter which one is on.

---

## 5. How each part works (file by file)

### 5.1 `EcommerceApplication.java` — the entry point
The `@SpringBootApplication` class. Running it starts the embedded Tomcat server and the whole
Spring context.

### 5.2 `bootstrap/DataSeeder.java` — the 50,000 rows
An `ApplicationRunner` that runs once at startup. It reads `app.seed.*` from
`application.yml`:
- Inserts 10 **categories**, then **50,000 products**.
- Uses `JdbcTemplate.batchUpdate(...)` in batches of 1000, which combined with the
  `rewriteBatchedStatements=true` JDBC flag inserts all 50k rows in a few seconds.
- It is **idempotent**: it counts existing rows and only tops up to the target, so restarts
  don't duplicate data.
- The random data is generated with a fixed seed (`new Random(42)`), so the dataset is the same
  on every machine.

### 5.3 `config/RedisConfig.java` — the Redis wiring
- `@EnableCaching` turns on Spring's annotation-based cache machinery.
- Defines a `RedisTemplate<String,Object>` whose **values are JSON** (via Jackson), so what you
  see in `redis-cli` is human-readable instead of JDK binary.
- Defines a `RedisCacheManager` (10-minute default TTL) used by the annotation style
  (`@Cacheable`). The project's own service uses the *manual* style so you can see the
  keys/TTL explicitly — see 5.5.

### 5.4 `config/OpenApiConfig.java` — the Swagger metadata
A small `@Bean` providing the title, version and description shown at the top of Swagger UI.

### 5.5 `service/ProductServiceWithCache.java` — ⬅ the star of the show
Implements the **cache-aside** pattern manually with `StringRedisTemplate`:

```
GET /api/products/1
  key = "ecom:product:1"
  ├─ redisTemplate.opsForValue().get(key)
  │     ├─ not null → CACHE HIT  → deserialize JSON → return   (no DB!)
  │     └─ null     → CACHE MISS → query MySQL → ProductDto.from(...)
  │                              → opsForValue().set(key, json, TTL=300s)
  │                              → return
```

Key points:
- **Keys** are namespaced: `ecom:product:{id}` and `ecom:products:category:{id}:page:{p}:size:{s}`.
- **TTL** comes from `app.cache.product-ttl-seconds` (300s) — the entry expires on its own.
- **Eviction / invalidation**: `update(...)` and `delete(...)` call `evictProduct(id)` and
  `evictCategoryPages(categoryId)`, so the next read is a fresh `CACHE MISS` instead of serving
  stale data.
- **Writes** (`create`) have nothing to evict because a brand-new id was never cached.
- Values are stored as **JSON**, so `GET ecom:product:1` in `redis-cli` returns readable text.

### 5.6 `service/ProductServiceWithoutCache.java` — ⛔ the control group
Exactly the same behaviour **without Redis**: every read goes straight to MySQL. Its `@Service`
annotation is commented out so only one implementation is active. Use it to *feel* the
difference (see section 11). It logs `NO CACHE: loaded product ... in XX ms`.

### 5.7 `service/ProductService.java` — the shared interface
Both implementations satisfy this interface, which is why the controller never has to change.

### 5.8 `controller/` — the REST layer
- `ProductController` (`/api/products`) and `CategoryController` (`/api/categories`).
- Handles HTTP, validation (`@Valid`), status codes, and carries the `@Tag`/`@Operation`
  Swagger annotations.
- Depends only on `ProductService`, so caching on/off is transparent to the API.

### 5.9 `dto/` — Java records with `from(...)`
- `ProductDto`, `CategoryDto`, `PageResponse<T>` are **immutable records**.
- Each has a **static `from(...)` factory** that maps an entity (or a `Page`) to the DTO.
- `CreateProductRequest` is the write-side record, with Jakarta validation annotations.
- Returning DTOs (not JPA entities) keeps the API contract stable and, importantly, gives us a
  clean object to **serialize into Redis as JSON**.

### 5.10 `entity/` + `repository/` — persistence
- `Product`/`Category` are JPA entities (`@Entity`), tables auto-created by
  `ddl-auto=update`.
- `ProductRepository.findByCategoryId(...)` is annotated with `@EntityGraph("category")` so the
  category is fetched in the **same** SQL query — avoiding the classic N+1 problem when mapping
  to DTOs.

### 5.11 `resources/application.yml` — configuration
Everything is wired here: MySQL URL, Redis host/port, cache TTL, seed settings, Swagger paths,
and log levels. Fully commented.

---

## 6. Project structure

```
Redis-Basics/
├── pom.xml                     # Maven build + all dependencies (heavily commented)
├── mvnw / mvnw.cmd             # Maven wrapper (no need to install Maven)
├── README.md                   # you are here
├── docs/
│   ├── 01-dependencies.md      # what every dependency does and why it is here
│   ├── 02-how-redis-caching-works.md
│   ├── 03-api-and-swagger.md
│   └── images/swagger-ui.png   # Swagger UI snapshot used above
└── src/main/
    ├── java/com/kodekerdos/ecommerce/
    │   ├── EcommerceApplication.java     # @SpringBootApplication entry point
    │   ├── bootstrap/DataSeeder.java     # seeds 50,000 products with JDBC batching
    │   ├── config/
    │   │   ├── RedisConfig.java          # RedisTemplate + RedisCacheManager + @EnableCaching
    │   │   └── OpenApiConfig.java        # Swagger metadata
    │   ├── controller/                   # REST endpoints (Swagger-annotated)
    │   ├── dto/                          # Java records + static from(...) factories
    │   ├── entity/                       # JPA entities (Product, Category)
    │   ├── repository/                   # Spring Data JPA repositories
    │   └── service/
    │       ├── ProductService.java              # shared interface
    │       ├── ProductServiceWithCache.java     # ✅ ACTIVE  (Redis)
    │       └── ProductServiceWithoutCache.java  # ⛔ disabled (MySQL only)
    └── resources/application.yml         # DB, Redis, cache, Swagger, seed config
```

---

## 7. Prerequisites

- **JDK 17+** (`java -version`)
- **MySQL** reachable on `localhost:3306` — this project uses *your local MySQL* (see section 12)
- **Redis** reachable on `localhost:6379` — running in Docker. This project reuses
  your existing Redis container (in this environment it is named `redis-cache`).
- No Maven install needed — the project ships the **Maven Wrapper**.

> On Windows PowerShell, invoke the wrapper as `.\mvnw.cmd ...`.
> The wrapper needs `JAVA_HOME` to be set. If it is not, set it for your session:
> ```powershell
> $env:JAVA_HOME = "C:\Program Files\Microsoft\jdk-17.0.14.7-hotspot"
> ```

---

## 8. Quick start

```powershell
# 1) Make sure MySQL (localhost:3306) and Redis (localhost:6379) are running:
docker ps --format "{{.Names}}`t{{.Ports}}"     # your redis container should show 6379

# 2) One-time: create the database + user on your local MySQL (see section 12).

# 3) Run the app (first run downloads Maven + dependencies, be patient)
.\mvnw.cmd spring-boot:run
```

On startup the `DataSeeder` fills the DB with **50,000 products** (takes a few seconds thanks
to JDBC batching). Watch the log for lines like:

```
DataSeeder : Inserted 10 categories.
DataSeeder : Seeding 50000 products (this uses fast JDBC batching)...
DataSeeder : Done: inserted 50000 products in 5347 ms. Total products = 50000
```

Then open:

- **Swagger UI** → <http://localhost:8081/swagger-ui.html>
- **Which service is active?** → <http://localhost:8081/api/products/strategy>

> The app runs on port **8081** (configurable via `server.port` in `application.yml`).
> Port 8080 is often taken by other tooling.

---

## 9. Watch the cache work (the whole point)

1. Call a product endpoint, e.g. <http://localhost:8081/api/products/1>. In the app log:
   ```
   CACHE MISS -> ecom:product:1 (loading from MySQL)
   Loaded product 1 from MySQL in 40 ms
   ```
2. Call it again. In the log:
   ```
   CACHE HIT  -> ecom:product:1 (served from Redis in ~0 ms)
   ```
3. Peek inside Redis (use your Redis container name — here it is `redis-cache`):
   ```powershell
   docker exec -it redis-cache redis-cli
   # then, inside redis-cli:
   KEYS ecom:*
   GET ecom:product:1        # you'll see the JSON we stored
   TTL ecom:product:1        # seconds until it expires
   ```
   Example value:
   ```
   {"id":1,"name":"Product #1 Premium Speaker","price":112.53,"stock":385,
    "categoryId":9,"categoryName":"Automotive","createdAt":"2026-12-14T05:59:19.402707Z"}
   ```
4. Call `PUT /api/products/1` (update). The service **evicts** the cached entry, so the next
   `GET` is a `CACHE MISS` again — this is cache invalidation.

---

## 10. Measured results

Real numbers from this machine (in-process, first call vs. repeat call):

| Endpoint | 1st call (CACHE MISS → MySQL) | 2nd call (CACHE HIT → Redis) |
|---|---|---|
| `GET /api/products/1`  | **1436 ms** | **116 ms** |
| `GET /api/products/5`  | **106 ms**  | **25 ms**  |

The log confirms the switch:
```
CACHE MISS -> ecom:product:5 (loading from MySQL)
CACHE HIT  -> ecom:product:5 (served from Redis in ~0 ms)
Updated product 5 and evicted its cache entry     <- PUT /api/products/5
CACHE MISS -> ecom:product:5 (loading from MySQL) <- next GET reloads fresh
```

> The very first request also pays one-time JVM/connection warm-up costs, so treat the *relative*
> difference (DB vs. Redis) as the meaningful signal, not the absolute milliseconds.

---

## 11. Switch to the "no cache" version (to feel the difference)

Open [ProductServiceWithCache.java](src/main/java/com/kodekerdos/ecommerce/service/ProductServiceWithCache.java)
and comment out its `@Service`; then uncomment the `@Service` in
[ProductServiceWithoutCache.java](src/main/java/com/kodekerdos/ecommerce/service/ProductServiceWithoutCache.java).
Restart and repeat the calls — now **every** read hits MySQL (`NO CACHE: loaded product ... in XX ms`),
and `GET /api/products/strategy` reports the no-cache implementation.

> Only one `@Service` may be active at a time, otherwise Spring cannot decide which
> `ProductService` to inject and startup fails.

---

## 12. MySQL + Redis setup

The app connects to MySQL on `localhost:3306` with database `ecommerce`, user `ecom`, password
`ecom` (see `src/main/resources/application.yml`). Create them once, connecting as an admin
user (e.g. `root`):

```sql
CREATE DATABASE ecommerce CHARACTER SET utf8mb4;
CREATE USER 'ecom'@'localhost' IDENTIFIED BY 'ecom';
CREATE USER 'ecom'@'%' IDENTIFIED BY 'ecom';
GRANT ALL PRIVILEGES ON ecommerce.* TO 'ecom'@'localhost';
GRANT ALL PRIVILEGES ON ecommerce.* TO 'ecom'@'%';
FLUSH PRIVILEGES;
```

Hibernate creates the `categories` and `products` tables automatically on startup
(`ddl-auto=update`), and the `DataSeeder` fills them with 50,000 products.

**Redis** is expected to already be running in Docker on `localhost:6379`. If it is stopped:
```powershell
docker start redis-cache
```

If you need to start a fresh Redis container:
```powershell
docker run -d --name redis-cache -p 6379:6379 redis:7
```

---

## 13. Endpoints at a glance

| Method | Path | Description |
|---|---|---|
| GET | `/api/products/strategy` | Show which service implementation is active |
| GET | `/api/products/{id}` | Get one product (cached) |
| GET | `/api/products?categoryId=1&page=0&size=20` | Paginated products of a category (cached) |
| GET | `/api/products/count` | Total number of products (sanity-check the seed) |
| POST | `/api/products` | Create a product |
| PUT | `/api/products/{id}` | Update a product (evicts its cache) |
| DELETE | `/api/products/{id}` | Delete a product (evicts its cache) |
| GET | `/api/categories` | List categories |

Full reference with request/response examples: [docs/03-api-and-swagger.md](docs/03-api-and-swagger.md).

---

## 14. Documentation index

| Doc | What it covers |
|---|---|
| [docs/01-dependencies.md](docs/01-dependencies.md) | Every Maven dependency and why it is needed |
| [docs/02-how-redis-caching-works.md](docs/02-how-redis-caching-works.md) | Cache-aside, keys, TTL, invalidation, how to observe it |
| [docs/03-api-and-swagger.md](docs/03-api-and-swagger.md) | REST endpoints, request/response examples, Swagger |

---

## 15. Troubleshooting

| Symptom | Fix |
|---|---|
| `Connection refused` to MySQL/Redis | Make sure MySQL (3306) and Redis (6379) are up: `docker start redis-cache` for Redis. |
| `Access denied for user 'ecom'` | Run the SQL in section 12 to create the `ecommerce` database and `ecom` user. |
| Ports 3306/6379 already in use | A MySQL/Redis is already running there — that is expected here; just don't start a second one. |
| `Port 8080 was already in use` | The app uses **8081** by default; if that is taken too, change `server.port` in `application.yml`. |
| `mvnw` complains about `JAVA_HOME` | Set `JAVA_HOME` (see section 7). |
| Seeding is slow | Make sure the JDBC URL contains `rewriteBatchedStatements=true` (it does by default). |
| Data re-seeds every start | It should not — the seeder is idempotent and only tops up to 50,000 rows. |
