# SmartRoute API reference

All paths are called through the gateway at http://localhost:8080. This file is extracted from service-contract.md, the specification the services and the frontend were written against. Sections are numbered as in that file.

## 5. Common JSON shapes

### Error body (every service and gateway)

```json
{
  "timestamp": "2026-12-18T05:00:00.123Z",
  "status": 400,
  "error": "Bad Request",
  "message": "Validation failed",
  "path": "/api/products",
  "details": { "price": "must be greater than 0" }
}
```

`details` is `null` unless it is a validation error (field → message). Handler mapping in every servlet service (`@RestControllerAdvice`): validation `400`, malformed JSON `400`, type mismatch `400`, `ResourceNotFoundException` `404`, `ConflictException` `409`, `BadRequestException` `400`, `ForbiddenException` `403`, `ServiceUnavailableException` `503`, `AccessDeniedException` `403`, unexpected `500` with generic message (log the exception).

### Page body

```json
{ "content": [], "page": 0, "size": 20, "totalElements": 0, "totalPages": 0, "first": true, "last": true }
```

Query parameters on every list endpoint: `page` (default 0), `size` (default 20, max 100), `sort=<field>,<asc|desc>`. Sort fields are whitelisted per endpoint; an unknown field returns `400`.

---

## 6. Gateway routing

All paths are forwarded unchanged (no `StripPrefix`), so services map `/api/...` themselves.

| Route id | Predicate | URI | Rate limit (replenish / burst) | Circuit breaker |
|---|---|---|---|---|
| `user-auth-route` | `Path=/api/auth/**` | `lb://user-service` | 2 / 10 | `userCB` |
| `user-route` | `Path=/api/users/**,/api/roles/**` | `lb://user-service` | env defaults | `userCB` |
| `product-route` | `Path=/api/products/**,/api/categories/**` | `lb://product-service` | env defaults | `productCB` |
| `order-route` | `Path=/api/orders/**` | `lb://order-service` | env defaults | `orderCB` |
| `payment-route` | `Path=/api/payments/**` | `lb://payment-service` | env defaults | `paymentCB` |

- Property prefix is `spring.cloud.gateway.server.webflux` (Spring Cloud 2025.0).
- Filters per route: `RequestRateLimiter` (Redis, key resolver bean `ipKeyResolver` using the client IP, `X-Forwarded-For` first value if present), then `CircuitBreaker` with `name`, `fallbackUri=forward:/fallback/<service-id>`, `statusCodes=502,503,504`.
- Rate limit exceeded: HTTP `429`.
- Circuit breaker: default time limiter 3 s, sliding window 10, minimum calls 5, failure rate 50 %, open state 10 s, half-open calls 3. Configured with a `Customizer<ReactiveResilience4JCircuitBreakerFactory>` bean (values from `resilience4j.*` style custom properties are not required).
- Fallback controller `@RequestMapping("/fallback/{serviceId}")` (all methods) returns `503` with error body, `message`: `<serviceId> is temporarily unavailable. Please try again later.`
- A gateway filter adds `X-Request-Id` (UUID if the client did not send one) to the forwarded request and the response.

### Request logging (gateway)

A `WebFilter` at very high precedence records every request whose path starts with `/api/` **except** `/api/admin/monitoring/**` and `OPTIONS`. It records method, raw path, normalized endpoint (numeric and UUID segments replaced with `{id}`), final status, duration in ms, target service id (route's service id, from the `GATEWAY_ROUTE_ATTR` route uri host), target instance `host:port` (from `GATEWAY_REQUEST_URL_ATTR`, which holds the load-balanced instance after the LB filter ran), client IP, user id (a gateway global filter running after security stores the principal name in an exchange attribute; `null` when unauthenticated) and an error message (status ≥ 400 → reason phrase or exception message). It saves to `audit_logs` on `Schedulers.boundedElastic()` without delaying the response and never fails the request when saving fails. The same data is logged at INFO: `gateway <METHOD> <path> -> <status> via <service> @ <host:port> (<ms> ms)`. A scheduled job deletes rows older than `LOG_RETENTION_DAYS`.

`audit_logs` columns: `id BIGINT PK AI`, `request_id VARCHAR(64)`, `method VARCHAR(10)`, `path VARCHAR(500)`, `endpoint VARCHAR(500)`, `status INT`, `duration_ms BIGINT`, `service_id VARCHAR(100)` null, `instance VARCHAR(150)` null, `client_ip VARCHAR(64)`, `user_id VARCHAR(64)` null, `error_message VARCHAR(500)` null, `created_at DATETIME(6)`; indexes on `created_at`, `status`, `service_id`, `endpoint`.

---

## 7. Monitoring API (served by the gateway itself, ADMIN only)

Base path `/api/admin/monitoring`. These are local controller endpoints, not proxied routes.

### `GET /services`

Polls the Eureka REST API (`<EUREKA_URL>/apps`, `Accept: application/json`, tolerate single-object-instead-of-array responses) and calls each instance's `healthCheckUrl` with a 2 s timeout in parallel. Keeps an in-memory "last seen" map (updated every 5 s by a scheduled task) and a configured list of expected services (`smartroute.monitoring.expected-services: user-service,product-service,order-service,payment-service,api-gateway`) so a stopped service is shown as `OFFLINE` instead of vanishing. The discovery server is added as a pseudo service `discovery-server` using `EUREKA_HEALTH_URL`. Service ids are lower-cased.

```json
{
  "generatedAt": "2026-12-18T05:00:00Z",
  "eurekaReachable": true,
  "services": [
    {
      "serviceId": "product-service",
      "status": "UP",
      "instanceCount": 2,
      "upCount": 2,
      "lastSeen": "2026-12-18T05:00:00Z",
      "instances": [
        {
          "instanceId": "product-service:8082",
          "host": "192.168.1.5",
          "port": 8082,
          "status": "UP",
          "healthStatus": "UP",
          "healthResponseMs": 12,
          "healthComponents": { "db": "UP", "diskSpace": "UP", "ping": "UP" },
          "homePageUrl": "http://192.168.1.5:8082/",
          "healthCheckUrl": "http://192.168.1.5:8082/actuator/health",
          "registeredAt": "2026-12-18T04:50:00Z",
          "lastRenewalAt": "2026-12-18T04:59:57Z",
          "renewalIntervalSeconds": 5,
          "leaseDurationSeconds": 15
        }
      ]
    }
  ]
}
```

- Service `status`: `UP` (all instances Eureka-UP and health-UP), `DEGRADED` (some but not all), `DOWN` (registered but none up), `OFFLINE` (expected or previously seen, no instance registered now).
- Instance `status`: Eureka status (`UP`, `DOWN`, `OUT_OF_SERVICE`, `STARTING`, `UNKNOWN`). `healthStatus`: `UP`, `DOWN`, `UNREACHABLE`, `UNKNOWN`.
- If Eureka cannot be reached: `eurekaReachable=false`, every expected service `OFFLINE`, HTTP 200.

### `GET /summary?hours=24`

```json
{
  "generatedAt": "...", "windowHours": 24,
  "totalRequests": 1240, "errorRequests": 31, "errorRate": 2.5,
  "avgResponseMs": 41.2, "p95ResponseMs": 120, "maxResponseMs": 903,
  "services": { "total": 6, "up": 5, "degraded": 0, "down": 0, "offline": 1 },
  "instances": { "total": 7, "up": 6 }
}
```

`errorRate` is a percentage with up to 2 decimals; errors are status ≥ 400.

### `GET /traffic?hours=24&intervalMinutes=60`

```json
[ { "bucket": "2026-12-18T04:00:00Z", "requests": 120, "errors": 3, "avgResponseMs": 38.5 } ]
```

Ordered ascending, empty buckets filled with zeros. `hours` 1..168, `intervalMinutes` 1..1440. Aggregation is done in Java from a projection query (`created_at`, `status`, `duration_ms`).

### `GET /service-stats?hours=24`

```json
[ { "service": "product-service", "requests": 700, "errors": 5, "errorRate": 0.71, "avgResponseMs": 33.0, "maxResponseMs": 400 } ]
```

### `GET /status-codes?hours=24`

```json
[ { "group": "2xx", "count": 1100 }, { "group": "3xx", "count": 0 }, { "group": "4xx", "count": 120 }, { "group": "5xx", "count": 20 } ]
```

### `GET /top-endpoints?hours=24&limit=10&sort=requests`

`sort` is `requests` or `slowest`.

```json
[ { "method": "GET", "endpoint": "/api/products", "requests": 500, "errors": 2, "avgResponseMs": 30.1 } ]
```

### `GET /logs?page=0&size=20&method=&status=&statusGroup=&service=&search=&from=&to=`

`status` exact code, `statusGroup` one of `2xx 3xx 4xx 5xx`, `search` matches path or user id or client IP (contains), `from`/`to` ISO instants. Sorted by `created_at` descending.

```json
{ "content": [ {
  "id": 1, "requestId": "…", "method": "GET", "path": "/api/products/5", "endpoint": "/api/products/{id}",
  "status": 200, "durationMs": 25, "service": "product-service", "instance": "192.168.1.5:8082",
  "clientIp": "127.0.0.1", "userId": "3", "errorMessage": null, "timestamp": "2026-12-18T05:00:00Z"
} ], "page": 0, "size": 20, "totalElements": 1, "totalPages": 1, "first": true, "last": true }
```

---

## 8. User service (`/api/auth`, `/api/users`, `/api/roles`)

Entities: `User(id, fullName, email unique, passwordHash, phone, enabled, roles ManyToMany(Role) via user_roles, createdAt, updatedAt, lastLoginAt)`, `Role(id, name unique)`. Roles seeded on startup: `USER`, `ADMIN`.

```text
UserResponse  { id, fullName, email, phone|null, roles:[string], enabled, createdAt, updatedAt, lastLoginAt|null }
LoginResponse { accessToken, tokenType:"Bearer", expiresIn:<seconds>, user:UserResponse }
```

| Method and path | Auth | Body → Response |
|---|---|---|
| `POST /api/auth/register` | public | `{fullName(2-100), email(valid, ≤150), password(8-72, at least one letter and one digit), phone?(≤20)}` → `201 UserResponse` (role `USER`); `409` duplicate email |
| `POST /api/auth/login` | public | `{email, password}` → `200 LoginResponse`; `401` message `Invalid email or password` (same message for unknown user and bad password); `403` message `Account is disabled` |
| `GET /api/users/me` | authenticated | → `UserResponse` |
| `PUT /api/users/me` | authenticated | `{fullName, phone?}` → `UserResponse` |
| `PUT /api/users/me/password` | authenticated | `{currentPassword, newPassword}` → `204`; `400` if current wrong |
| `GET /api/users?search=&role=&enabled=&page&size&sort` | ADMIN | → page of `UserResponse` (search on name or email; sort fields `id,fullName,email,createdAt`) |
| `GET /api/users/{id}` | ADMIN | → `UserResponse` |
| `PUT /api/users/{id}/roles` | ADMIN | `{roles:["ADMIN","USER"]}` (non-empty, known names) → `UserResponse` |
| `PUT /api/users/{id}/status` | ADMIN | `{enabled:boolean}` → `UserResponse`; admin cannot disable self |
| `DELETE /api/users/{id}` | ADMIN | → `204`; admin cannot delete self |
| `GET /api/roles` | ADMIN | → `["ADMIN","USER"]` |

Rules: the last remaining ADMIN cannot lose the `ADMIN` role, be disabled or deleted (`409`). A disabled user cannot log in. `lastLoginAt` updated on login. Emails stored lower-case.

---

## 9. Product service (`/api/products`, `/api/categories`, `/internal/products`)

Entities: `Category(id, name unique, description, createdAt, updatedAt)`, `Product(id, name, description, sku unique, price, stockQuantity, active, imageUrl, category ManyToOne, createdAt, updatedAt)`. Indexes: `products(name)`, `products(category_id)`, `products(active)`. A few seed categories and products are inserted on first startup when the tables are empty (`CommandLineRunner`).

```text
CategoryRequest   { name(2-100), description?(≤500) }
CategoryResponse  { id, name, description, productCount, createdAt, updatedAt }
ProductRequest    { name(2-150), description?(≤2000), sku(3-50), price(>0, max 12,2), stockQuantity(>=0), categoryId(required), imageUrl?(≤500), active?(default true) }
ProductResponse   { id, name, description, sku, price, stockQuantity, active, imageUrl, categoryId, categoryName, createdAt, updatedAt }
```

| Method and path | Auth | Notes |
|---|---|---|
| `GET /api/categories` | public | list (not paged), sorted by name |
| `GET /api/categories/{id}` | public | |
| `POST /api/categories` | ADMIN | `201`; `409` duplicate name |
| `PUT /api/categories/{id}` | ADMIN | |
| `DELETE /api/categories/{id}` | ADMIN | `204`; `409` if it still has products |
| `GET /api/products?search=&categoryId=&minPrice=&maxPrice=&active=&page&size&sort` | public | page of `ProductResponse`; `search` matches name, sku or description (case-insensitive contains); non-admin callers always see only `active=true`; ADMIN honours `active` (absent = all). Sort fields `id,name,price,stockQuantity,createdAt` (default `createdAt,desc`) |
| `GET /api/products/{id}` | public | inactive products are `404` for non-admins |
| `POST /api/products` | ADMIN | `201`; `409` duplicate sku; `404` unknown category |
| `PUT /api/products/{id}` | ADMIN | |
| `DELETE /api/products/{id}` | ADMIN | `204` |

Internal (header `X-Internal-Key`):

```text
POST /internal/products/reserve   { items:[{productId, quantity}] }  → 200 { items:[{productId, productName, unitPrice, quantity}] }
POST /internal/products/release   { items:[{productId, quantity}] }  → 204
```

`reserve` is all-or-nothing in one transaction: items sorted by product id, each decremented with an atomic `UPDATE products SET stock_quantity = stock_quantity - :q WHERE id = :id AND active = true AND stock_quantity >= :q`; zero rows updated → `404` if the product does not exist or is inactive, otherwise `409` `Insufficient stock for product <id>`, and the transaction rolls back. `release` adds the quantities back.

---

## 10. Order service (`/api/orders`, `/internal/orders`)

Entities: `Order(id, userId, userEmail, status, totalAmount, currency, shippingAddress, paymentId, createdAt, updatedAt)` table `orders`; `OrderItem(id, order ManyToOne, productId, productName, unitPrice, quantity, lineTotal)` table `order_items`. Indexes: `orders(user_id)`, `orders(status)`, `orders(created_at)`, `order_items(order_id)`.

Status enum: `CREATED`, `PAID`, `PAYMENT_FAILED`, `SHIPPED`, `DELIVERED`, `CANCELLED`. Allowed transitions: `CREATED→PAID|PAYMENT_FAILED|CANCELLED`, `PAYMENT_FAILED→PAID|PAYMENT_FAILED|CANCELLED`, `PAID→SHIPPED`, `SHIPPED→DELIVERED`. Anything else `409`.

```text
OrderCreateRequest { items:[{productId(required), quantity(1-100)}] (1-50 items, duplicate products merged), shippingAddress(5-500) }
OrderItemResponse  { productId, productName, unitPrice, quantity, lineTotal }
OrderResponse      { id, userId, userEmail, status, totalAmount, currency, shippingAddress, paymentId|null, items:[OrderItemResponse], createdAt, updatedAt }
```

| Method and path | Auth | Notes |
|---|---|---|
| `POST /api/orders` | authenticated | reserves stock through product-service, saves the order as `CREATED` with price snapshots, `201 OrderResponse`. If saving fails after reserving, stock is released (compensating action). `404` unknown product, `409` insufficient stock, `503` product-service unavailable |
| `GET /api/orders/my?status=&page&size` | authenticated | own orders, newest first |
| `GET /api/orders/{id}` | owner or ADMIN | `403` for other users |
| `PUT /api/orders/{id}/cancel` | owner or ADMIN | only `CREATED` or `PAYMENT_FAILED`; releases stock; `409` otherwise |
| `GET /api/orders?status=&userId=&page&size&sort` | ADMIN | sort fields `id,createdAt,totalAmount,status` |
| `PUT /api/orders/{id}/status` | ADMIN | `{status}` limited to `SHIPPED`, `DELIVERED`, `CANCELLED` (transition rules above) |

Internal (header `X-Internal-Key`):

```text
GET /internal/orders/{id}                       → { id, userId, status, totalAmount, currency }
PUT /internal/orders/{id}/payment-result        { status:"PAID"|"PAYMENT_FAILED", paymentId } → 204   (409 on invalid transition)
```

Product client: `@LoadBalanced RestClient.Builder` calling `http://product-service/internal/products/...` with header `X-Internal-Key` and `X-Request-Id` when available. Connection timeout 2 s, read timeout 5 s. Product 404 → `ResourceNotFoundException`, 409 → `ConflictException`, 5xx or I/O error → `ServiceUnavailableException`.

---

## 11. Payment service (`/api/payments`)

Entity `Payment(id, orderId, userId, amount, currency, method, status, transactionReference, failureReason, idempotencyKey, createdAt)` table `payments`. Unique `(user_id, idempotency_key)`. Indexes: `payments(order_id)`, `payments(user_id)`, `payments(status)`, `payments(created_at)`.

Enums: `method` ∈ `CARD UPI NET_BANKING WALLET`; `status` ∈ `SUCCESS FAILED`. This service is a **simulation**: it never receives card numbers, never calls a real gateway; request DTOs have no card fields.

```text
PaymentRequest  { orderId(required), method(required), simulateOutcome?: "SUCCESS"|"FAILURE", idempotencyKey?(≤64) }
PaymentResponse { id, orderId, userId, amount, currency, method, status, transactionReference, failureReason|null, idempotencyKey|null, createdAt }
```

| Method and path | Auth | Notes |
|---|---|---|
| `POST /api/payments` | authenticated | header `Idempotency-Key` is an alternative to the body field. Flow: read the order from order-service (`/internal/orders/{id}`), `404` unknown order, `403` if not the owner, `409` if order status is not `CREATED` or `PAYMENT_FAILED`; same `(user, idempotencyKey)` returns the stored payment with `200`; otherwise simulate (`simulateOutcome` default `SUCCESS`), transaction reference `SIM-<uuid>`, failure reason `Simulated payment failure` for `FAILED`; save and tell order-service (`payment-result`) in the same transaction (if the order update fails, roll the payment back and return `503`). `201 PaymentResponse` |
| `GET /api/payments/my?status=&page&size` | authenticated | own payments |
| `GET /api/payments/{id}` | owner or ADMIN | |
| `GET /api/payments/order/{orderId}` | owner or ADMIN | list for one order |
| `GET /api/payments?status=&orderId=&page&size&sort` | ADMIN | sort fields `id,createdAt,amount,status` |

Order client: same pattern as the order service's product client (`@LoadBalanced RestClient.Builder`, `http://order-service/internal/orders/...`).

---

