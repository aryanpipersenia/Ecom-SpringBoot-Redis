# 03 — API reference & Swagger

Base URL: `http://localhost:8081`

---

## 1. Swagger UI (interactive docs)

springdoc-openapi generates the docs from the controller annotations at runtime. Once the app
is running:

| URL | What it is |
|---|---|
| <http://localhost:8081/swagger-ui.html> | **Swagger UI** — expand any endpoint, click **Try it out**, and send real requests from the browser. |
| <http://localhost:8081/v3/api-docs> | The raw **OpenAPI 3** JSON document (feed it to Postman, code generators, etc). |

How the docs are produced:

- [`OpenApiConfig`](../src/main/java/com/kodekerdos/ecommerce/config/OpenApiConfig.java) sets the
  title/description.
- `@Tag` on a controller groups its endpoints; `@Operation`/`@Parameter` describe each one.
- `@Schema` on the DTOs documents the request/response bodies.
- Jakarta Validation annotations (`@NotBlank`, `@Positive`) also surface as constraints.

---

## 2. Endpoints

### `GET /api/products/strategy`

Tells you which `ProductService` implementation is currently active — handy after you switch
between the cached and non-cached versions.

```json
{ "activeStrategy": "WITH CACHE (ProductServiceWithCache -> Redis)" }
```

---

### `GET /api/products/{id}`

Get one product. **This is the caching demo endpoint.** First call = `CACHE MISS`, repeats =
`CACHE HIT`.

```
GET /api/products/1
```
```json
{
  "id": 1,
  "name": "Product #1 Portable Speaker",
  "description": "Auto-generated description for Product #1 Portable Speaker.",
  "price": 123.45,
  "stock": 87,
  "categoryId": 3,
  "categoryName": "Home & Kitchen",
  "createdAt": "2026-12-14T09:00:00Z"
}
```

Errors: `404 Not Found` if the product does not exist.

---

### `GET /api/products?categoryId={id}&page={p}&size={n}`

Paginated list of products in a category. Each `(categoryId, page, size)` combination is
cached separately.

```
GET /api/products?categoryId=1&page=0&size=5
```
```json
{
  "content": [ { "id": 12, "name": "Product #12 ...", "...": "..." } ],
  "page": 0,
  "size": 5,
  "totalElements": 5007,
  "totalPages": 1002,
  "last": false
}
```

Query parameters:

| Name | Default | Notes |
|---|---|---|
| `categoryId` | — (required) | see `GET /api/categories` |
| `page` | `0` | zero-based |
| `size` | `20` | page size |

---

### `GET /api/products/count`

```json
{ "count": 50000 }
```
Sanity-check that the seeder did its job.

---

### `POST /api/products`

Create a product. The body is validated (see [CreateProductRequest](../src/main/java/com/kodekerdos/ecommerce/dto/CreateProductRequest.java)).

```
POST /api/products
Content-Type: application/json
```
```json
{
  "name": "Mechanical Keyboard",
  "description": "Tactile switches",
  "price": 89.99,
  "stock": 25,
  "categoryId": 1
}
```
Returns `201 Created` with the new product (including its generated `id`).

Invalid payload → `400 Bad Request`:
```json
{
  "name": "name is required",
  "price": "price must be greater than 0"
}
```

---

### `PUT /api/products/{id}`

Update a product (same body as POST). When caching is on, the cached entry for this product (and
the cached pages of its category) is **evicted**, so the next read is fresh.

```
PUT /api/products/1
```

---

### `DELETE /api/products/{id}`

Deletes the product and evicts its cache entries. Returns `204 No Content`.

---

### `GET /api/categories`

```json
[
  { "id": 1, "name": "Electronics" },
  { "id": 2, "name": "Books" }
]
```

---

## 3. Try it from the command line (curl / PowerShell)

```powershell
# one product (call twice and watch the app log: MISS then HIT)
curl http://localhost:8081/api/products/1

# a category page
curl "http://localhost:8081/api/products?categoryId=1&page=0&size=5"

# create
curl -X POST http://localhost:8081/api/products `
     -H "Content-Type: application/json" `
     -d '{"name":"Mechanical Keyboard","description":"Tactile switches","price":89.99,"stock":25,"categoryId":1}'

# update (evicts the cache)
curl -X PUT http://localhost:8081/api/products/1 `
     -H "Content-Type: application/json" `
     -d '{"name":"Updated name","description":"x","price":10.00,"stock":5,"categoryId":1}'

# which strategy is active?
curl http://localhost:8081/api/products/strategy
```

> `curl` on Windows PowerShell is an alias for `Invoke-WebRequest`, so the `-X`/`-d` flags may
> not behave. Use `curl.exe` explicitly, or use Swagger UI for the POST/PUT/DELETE calls.

---

## 4. HTTP status codes used

| Code | When |
|---|---|
| `200 OK` | successful read/update |
| `201 Created` | product created |
| `204 No Content` | product deleted |
| `400 Bad Request` | validation failed or unknown `categoryId` |
| `404 Not Found` | product id does not exist |
