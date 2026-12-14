# 02 — How Redis caching works (in this project)

This is the core document. Read it top to bottom once, then experiment.

---

## 1. What is Redis?

Redis is an **in-memory data store**: it keeps all data in RAM, so reads/writes take
microseconds instead of the milliseconds a disk-based database needs. It is typically used as
a **cache** (and also for sessions, rate limiting, queues, pub/sub...).

Key facts:

- It is a **key → value** store. Our keys look like `ecom:product:1`.
- Values here are **JSON strings** (we decide the format via Jackson).
- It is **separate from MySQL**. MySQL stays the *source of truth*; Redis holds *copies*.
- Entries can have a **TTL** (time to live); after it expires, the key vanishes automatically.

> Why a copy is acceptable: if Redis loses data, the app just runs slower (it reloads from
> MySQL). That is exactly why caches are easy to add — the cache is disposable.

---

## 2. The problem caching solves

Without a cache, every read of the same product does the same expensive work:

```
GET /api/products/1  →  MySQL query  (open connection, parse SQL, read rows, map to objects)
GET /api/products/1  →  MySQL query  (exactly the same, again...)
GET /api/products/1  →  MySQL query  (again...)
```

Products are read far more often than they change (the "read-heavy" pattern), so repeating
that work is wasteful. A cache stores the answer the first time and serves it instantly after.

---

## 3. The pattern we use: **cache-aside**

In [`ProductServiceWithCache.getById`](../src/main/java/com/kodekerdos/ecommerce/service/ProductServiceWithCache.java):

```
1. key = "ecom:product:" + id
2. value = Redis.GET(key)
3. if value != null:                 → CACHE HIT  → return value           (no DB!)
4. else:
     dto = MySQL.find(id)            → CACHE MISS → load from DB
     Redis.SET(key, toJson(dto), TTL=300s)        → store for next time
     return dto
```

This is called **cache-aside** (the application code, *aside* from the DB, manages the cache).
It is the most common caching pattern and the easiest to reason about.

---

## 4. Keys and naming

```java
private static final String PRODUCT_KEY_PREFIX        = "ecom:product:";           // ecom:product:{id}
private static final String CATEGORY_PAGE_KEY_PREFIX  = "ecom:products:category:"; // + {id}:page:{p}:size:{s}
```

Good keys are:

- **Namespaced** with a prefix (`ecom:`) so they don't clash with other data in the same Redis.
- **Deterministic** — the same logical request always maps to the same key.
- **Granular** — note that pagination is part of the key: `...:page:0:size:20` is cached
  separately from `...:page:1:size:20`.

---

## 5. TTL (time to live) — the safety net

We set the entry to expire after 300 seconds (`app.cache.product-ttl-seconds`):

```java
redisTemplate.opsForValue().set(key, writeJson(dto), ttl);
```

The TTL guarantees that even if we forget to invalidate something, the stale copy disappears on
its own and gets reloaded from MySQL. It is your "eventual consistency" backstop.

---

## 6. Invalidation — keeping the cache correct

A cached copy becomes **stale** when the underlying row changes. Whenever we write, we remove
the affected keys:

- `create(...)` → nothing to evict (a brand-new id was never cached).
- `update(...)` → delete `ecom:product:{id}` **and** all cached pages of that category.
- `delete(...)` → same as update.

```java
private void evictProduct(Long id) {
    redisTemplate.delete(PRODUCT_KEY_PREFIX + id);
}
```

> "There are only two hard things in computer science: cache invalidation and naming things."
> This project keeps invalidation deliberately simple so you can *see* it happen.

---

## 7. How to observe it (do this)

**App logs** — the service logs every hit/miss:

```
CACHE MISS -> ecom:product:1 (loading from MySQL)
Loaded product 1 from MySQL in 11 ms
CACHE HIT  -> ecom:product:1 (served from Redis in ~0 ms)
```

**redis-cli** — inspect the actual data:

```powershell
# use your Redis container name (in this setup it is "redis-cache")
docker exec -it redis-cache redis-cli
```
```text
127.0.0.1:6379> KEYS ecom:*
1) "ecom:product:1"
2) "ecom:products:category:2:page:0:size:20"
127.0.0.1:6379> TYPE ecom:product:1
string
127.0.0.1:6379> GET ecom:product:1
"{\"id\":1,\"name\":\"Product #1 ...\",\"price\":123.45,...}"
127.0.0.1:6379> TTL ecom:product:1
(integer) 287
127.0.0.1:6379> DEL ecom:product:1        # force the next read to be a MISS
```

**Real-time** — watch what the app sends to Redis:

```text
127.0.0.1:6379> MONITOR
```

---

## 8. The declarative alternative: `@Cacheable`

Everything above can be done for you by Spring's cache annotations. `RedisConfig` already has
`@EnableCaching` and a `RedisCacheManager`, so you could write:

```java
@Cacheable(cacheNames = "products", key = "#id")
@Transactional(readOnly = true)
public ProductDto getById(Long id) {
    // only the MySQL code — no Redis lines at all
}
```

and evict with:

```java
@CacheEvict(cacheNames = "products", key = "#id")
public ProductDto update(Long id, CreateProductRequest request) { ... }
```

Trade-offs:

| | Manual `RedisTemplate` (this project's code) | Annotation `@Cacheable` |
|---|---|---|
| Visible HIT/MISS logs & key control | ✅ explicit | ❌ hidden in a proxy |
| Lines of code | more | very few |
| Learning value | high | you must know what it does |
| Production ergonomics | verbose | ✅ idiomatic |

Learn with the manual version; ship with the annotation version.

---

## 9. Common pitfalls (worth remembering)

- **Cache stampede / thundering herd:** when a popular key expires, many requests miss at once
  and hammer the DB. Mitigations: short randomized TTLs, locking, or "stale-while-revalidate".
- **Stale reads:** solved here by eviction + TTL. In distributed systems you also need a
  strategy for invalidation across instances (Redis pub/sub, versioned keys, ...).
- **Unbounded memory:** always set a TTL (and/or a max-memory policy in Redis, e.g.
  `maxmemory-policy allkeys-lru`), otherwise Redis fills RAM.
- **`KEYS` in production:** `redisTemplate.keys("*")` scans the whole keyspace (O(N)). Fine for
  learning; use `SCAN` or maintain an explicit key set in real systems.
- **Caching the wrong thing:** cache expensive, frequently-read, rarely-changed data. Caching a
  value that changes on every request just adds overhead.

---

## 10. Try it yourself

1. `GET /api/products/1` twice — watch MISS then HIT.
2. `DELETE` the key in redis-cli, then `GET` again — you'll see a MISS.
3. `PUT /api/products/1` — the service evicts the key.
4. Comment `@Service` in `ProductServiceWithCache` and uncomment it in
   `ProductServiceWithoutCache`, restart, and repeat — now every call is a DB hit. Compare the
   logged milliseconds.
