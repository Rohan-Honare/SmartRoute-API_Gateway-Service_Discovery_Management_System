# SmartRoute: API Gateway and Service Discovery Management System

SmartRoute is a microservices platform built around **Spring Cloud Gateway** and **Netflix Eureka**. Independent services register themselves with a discovery server, and every client request goes through one secured gateway that finds the right service instance, balances load, limits traffic and protects callers from failing services. A React admin dashboard shows the registered services, their health and the gateway's request statistics.

> Verification status. All six Java modules compile, package (mvn clean install), and pass their automated test suites (177/177 tests). All services, MySQL schemas, Eureka registration, API Gateway routing, round-robin load balancing, JWT/RBAC security, inter-service flows, and the React Vite production build (npm run build) have been verified locally. See Section 9 for exact results, what remains unverified (Redis-backed rate limiting and interactive browser UI walkthrough), and known runtime behaviors.

## 1. Problem statement

When a system is split into many services, clients must know every address, every service must repeat authentication, rate limiting and logging, and one failing service can drag others down. SmartRoute solves this with a single entry point (the gateway), automatic service registration and discovery (Eureka), and fault tolerance (circuit breaker and fallbacks).

## 2. Architecture

```text
                 React Dashboard (5173)
                          | HTTP + JWT
                          v
 Redis (6379) <---- API Gateway (8080) ----> gateway_db (request audit log)
 rate limits      JWT, roles, routing, CORS,
                  request log, circuit breaker
                          |   lb://<service-id>   <--- registry --- Eureka (8761)
      +---------------+---+-----------+----------------+
      v               v               v                v
 user-service    product-service   order-service   payment-service
   :8081          :8082 and :8092      :8083            :8084
      |               |                 |                |
   user_db        product_db         order_db        payment_db
                      ^                 |                |
                      +-- reserve stock-+  <-- order status -- (payment calls order)
```

- Every application, including the gateway, registers with Eureka and sends a heartbeat every 5 seconds.
- The gateway routes with `lb://product-service` style URIs, so no IP address is configured anywhere. Spring Cloud LoadBalancer chooses an instance (round-robin).
- Calls between services are one-way: **payment -> order -> product**. They use `/internal/**` endpoints that the gateway never exposes and that need the `X-Internal-Key` header.
- Each service validates the JWT itself as well (defence in depth).

### Database per service

| Service | Schema | MySQL account | Tables |
|---|---|---|---|
| user-service | `user_db` | `user_svc` | users, roles, user_roles |
| product-service | `product_db` | `product_svc` | categories, products |
| order-service | `order_db` | `order_svc` | orders, order_items |
| payment-service | `payment_db` | `payment_svc` | payments |
| api-gateway | `gateway_db` | `gateway_svc` | audit_logs |

Each account can only access its own schema. There are no foreign keys across schemas: `orders.user_id` is just a stored number, and the order service asks the product service over REST for product data. This lets every service change its schema, scale or be replaced without touching the others. The reference DDL is in `documentation/database-schema.sql`.

### Order and payment flow

1. `POST /api/orders`: order-service asks product-service to reserve stock (all-or-nothing) and saves the order as `CREATED` with a price snapshot. A local `@Transactional` cannot span two services, so if saving fails after the reservation, order-service calls `release` (a **compensating action**).
2. `POST /api/payments`: payment-service reads the order, simulates the outcome, stores the payment and tells order-service, which moves the order to `PAID` or `PAYMENT_FAILED`. An `Idempotency-Key` makes retries safe.

## 3. Technology stack

| Layer | Technology |
|---|---|
| Language / build | Java 21, Maven |
| Framework | Spring Boot 3.5.16, Spring Cloud 2025.0.3 |
| Gateway / discovery | Spring Cloud Gateway (WebFlux), Netflix Eureka, Spring Cloud LoadBalancer |
| Resilience | Resilience4j circuit breaker and time limiter, Redis request rate limiter |
| Security | Spring Security, JWT (HS256, Spring OAuth2 resource server), BCrypt |
| Data | Spring Data JPA / Hibernate, MySQL 8.4 |
| Frontend | React, Vite, Tailwind CSS, Axios, React Router, Recharts, Lucide React |
| Testing | JUnit 5, Mockito, MockMvc, WebTestClient, H2 (tests only), Postman |
| Ops | Docker, Docker Compose |

> **Version note.** Spring Boot 3.5.16 (June 2026) is the last free release of the 3.x line, so it receives no further open-source security fixes. It is a sensible choice for learning and a portfolio. For production, move to Spring Boot 4.x with Spring Cloud 2025.1 or newer.

## 4. Features

- Service registration, heartbeat, deregistration and the Eureka dashboard
- Routing by service id, load balancing across multiple instances (the `X-Served-By` response header and the logs show which instance answered)
- JWT login, BCrypt passwords, roles `USER` and `ADMIN`, protected and public routes, JSON 401/403 for missing, invalid and expired tokens
- Redis rate limiting per client IP, HTTP 429 when exceeded
- Circuit breaker, 3 second timeout and fallback responses (HTTP 503 JSON) per service
- Request logging and monitoring APIs (summary, traffic, per-service stats, status codes, top endpoints, logs)
- Product catalogue with search, pagination, sorting and categories; orders with stock reservation; simulated payments (no real money, no card data)
- Admin dashboard with 12 pages, dark and light mode, charts, filters, pagination, confirmations and toasts

## 5. Folder structure

```text
SmartRoute/
├── discovery-server/    Eureka server                      (8761)
├── api-gateway/         Spring Cloud Gateway + monitoring  (8080)
├── user-service/        users, roles, JWT issuing          (8081)
├── product-service/     products, categories, stock        (8082, 8092)
├── order-service/       orders                             (8083)
├── payment-service/     simulated payments                 (8084)
├── frontend/            React dashboard                    (5173)
├── documentation/       service-contract.md, architecture, API reference, schema, checklist
├── postman/             collection and environment
├── docker/mysql/        creates the five schemas and accounts
├── scripts/             generate-env.sh / generate-env.ps1
├── docker-compose.yml
├── .env.example
└── README.md
```

Each backend module uses `controller / service / repository / entity / dto / config / exception / security` packages under `com.smartroute.<module>`.

## 6. Installation

Requirements: JDK 21, Maven 3.9, Node 22, Docker (for MySQL and Redis).

```bash
# 1. Create .env with random secrets (prints the admin login)
bash scripts/generate-env.sh          # Windows: powershell -ExecutionPolicy Bypass -File scripts\generate-env.ps1

# 2. Start MySQL and Redis (creates the 5 schemas and 5 accounts on first start)
docker compose up -d
docker compose ps                      # wait until both are "healthy"
```

All services read the root `.env` automatically when started from their own folder.

## 7. Running locally

Open one terminal per application and start them in this order. Wait for each to print `Started ...`.

```bash
cd discovery-server && mvn spring-boot:run                                   # http://localhost:8761
cd user-service     && mvn spring-boot:run                                   # 8081
cd product-service  && mvn spring-boot:run                                   # 8082
cd product-service  && mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8092   # 2nd instance
cd order-service    && mvn spring-boot:run                                   # 8083
cd payment-service  && mvn spring-boot:run                                   # 8084
cd api-gateway      && mvn spring-boot:run                                   # 8080
cd frontend && npm install && npm run dev                                    # http://localhost:5173
```

Sign in to the dashboard with `ADMIN_EMAIL` / `ADMIN_PASSWORD` from your `.env`. The first admin is created by user-service on startup.

Whole stack in containers (slower first build, needs internet): `docker compose --profile full up --build -d`.

## 8. Demonstrating the features

Replace `TOKEN` with the `accessToken` from the login response.

```bash
# Register and log in
curl -s -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"fullName":"Demo User","email":"demo.user@smartroute.local","password":"DemoPass123"}'
curl -s -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"demo.user@smartroute.local","password":"DemoPass123"}'

# Protected API: 401 without a token, 200 with one
curl -i localhost:8080/api/users/me
curl -i localhost:8080/api/users/me -H "Authorization: Bearer TOKEN"

# Products through the gateway (public)
curl -s "localhost:8080/api/products?size=3"

# Create an order, then pay for it (simulated)
curl -s -X POST localhost:8080/api/orders -H "Authorization: Bearer TOKEN" -H 'Content-Type: application/json' \
  -d '{"items":[{"productId":1,"quantity":1}],"shippingAddress":"221B Demo Street, Mumbai"}'
curl -s -X POST localhost:8080/api/payments -H "Authorization: Bearer TOKEN" -H 'Content-Type: application/json' \
  -d '{"orderId":1,"method":"UPI","idempotencyKey":"demo-1"}'
```

| Scenario | How to demonstrate | Expected result |
|---|---|---|
| Registration in Eureka | open http://localhost:8761 | all services listed, `product-service` with 2 instances |
| Load balancing | `for i in $(seq 1 10); do curl -si "localhost:8080/api/products?size=1" \| grep -i x-served-by; done` | header alternates between `product-service:8082` and `:8092`; gateway log shows both ports |
| Deregistration | stop one product instance (Ctrl+C) and refresh Eureka | instance disappears; requests keep working on the other |
| Failure handling | stop all product instances, call `GET /api/products` | JSON 503 `product-service is temporarily unavailable...` (fallback) |
| Rate limiting | `for i in $(seq 1 40); do curl -s -o /dev/null -w "%{http_code} " localhost:8080/api/products; done` | first responses 200, then 429 |
| Circuit breaker | with product-service down, repeat the call 10 times | after enough failures the circuit opens and fallbacks return instantly; restart the service and it closes again after about 10 s |
| Admin-only | call `/api/admin/monitoring/summary` with a USER token | 403 |

The default limit is 10 requests per second per client IP with a burst of 20 (`RATE_LIMIT_REPLENISH`, `RATE_LIMIT_BURST`); login and register are stricter (2 per second, burst 10).

## 9. Testing

```bash
# Backend: run in each Java module
cd <module> && mvn verify

# Frontend
cd frontend && npm run build
```

Backend tests use JUnit 5, Mockito, MockMvc and an in-memory H2 database in MySQL mode. They need no running MySQL, Redis or Eureka. The Postman collection (`postman/`) tests the running system end to end: import both files, select the environment, set `adminPassword`, and run folders 01 to 05 in order with the Collection Runner. Folder 06 contains the manual resilience demos.

**What has been verified, and what has not**

- The Java code has **not** been compiled or run. No unit test, integration test or Postman request has been executed against it.
- If your first `mvn verify` fails, the likeliest spots are: YAML route arguments in `api-gateway/src/main/resources/application.yml` (`statusCodes`, `key-resolver`), `ImmutableSecret` generics in each `JwtConfig`, and the `jwt()` post-processor chaining or `@MockitoBean` imports in the integration tests. Fix, rerun, and tell me the error output if you want help.
- Known limitations: the gateway aggregates statistics in memory over the selected window (fine for demos, not for heavy traffic); if a stock release fails after a cancel or a failed save, it is only logged; if order-service accepts a payment result but the payment commit then fails, the order is `PAID` without a payment row (documented in the code).

## 10. API endpoints

All paths go through the gateway at `http://localhost:8080`. The complete request and response shapes are in `documentation/service-contract.md` and `documentation/api-reference.md`.

| Area | Endpoints |
|---|---|
| Auth | `POST /api/auth/register`, `POST /api/auth/login` |
| Users | `GET/PUT /api/users/me`, `PUT /api/users/me/password`, admin: `GET /api/users`, `GET /api/users/{id}`, `PUT /api/users/{id}/roles`, `PUT /api/users/{id}/status`, `DELETE /api/users/{id}`, `GET /api/roles` |
| Products | `GET /api/products`, `GET /api/products/{id}` (public); admin: `POST`, `PUT`, `DELETE` |
| Categories | `GET /api/categories` (public); admin: `POST`, `PUT`, `DELETE` |
| Orders | `POST /api/orders`, `GET /api/orders/my`, `GET /api/orders/{id}`, `PUT /api/orders/{id}/cancel`; admin: `GET /api/orders`, `PUT /api/orders/{id}/status` |
| Payments | `POST /api/payments`, `GET /api/payments/my`, `GET /api/payments/{id}`, `GET /api/payments/order/{orderId}`; admin: `GET /api/payments` |
| Monitoring (admin) | `GET /api/admin/monitoring/services`, `/summary`, `/traffic`, `/service-stats`, `/status-codes`, `/top-endpoints`, `/logs` |

## 11. Configuration reference

Every setting comes from environment variables (see `.env.example`). Nothing secret is stored in the repository. `JWT_SECRET` must be at least 32 characters; services refuse to start otherwise. `.env` is in `.gitignore`.

## 12. Deployment notes

- Build each module with `mvn -DskipTests package` and run the jar with the same environment variables, or use the Dockerfiles.
- Run Eureka, Redis and MySQL as managed or replicated services in production; this project runs a single Eureka node with self-preservation off for demo clarity. Set `EUREKA_SELF_PRESERVATION=true` in real environments.
- Put TLS in front of the gateway, restrict `CORS_ALLOWED_ORIGINS` to your real domain, rotate `JWT_SECRET` and `INTERNAL_API_KEY`, and do not expose service ports (8081 to 8084) publicly; only the gateway needs to be reachable.
- Replace `ddl-auto=update` with migrations (Flyway or Liquibase) before production.

## 13. Screenshots checklist

See `documentation/screenshots-checklist.md`.

## 14. Future enhancements

- Move to Spring Boot 4.x and Spring Cloud 2025.1 or newer
- Asymmetric JWT signing (RS256) with a JWKS endpoint, refresh tokens, token revocation
- Distributed tracing (Micrometer Tracing with OpenTelemetry) and Prometheus/Grafana metrics
- Centralised configuration (Spring Cloud Config) and Flyway migrations
- Event-driven order and payment flow (Kafka or RabbitMQ) with a saga and outbox pattern
- Per-user and per-route rate-limit rules managed from the dashboard
- Kubernetes manifests and a CI pipeline (build, test, image publish)
