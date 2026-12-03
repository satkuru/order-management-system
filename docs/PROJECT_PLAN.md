# Order Management System — Project Plan & Contract (PM)

## Team / Roles
| Role | Owns |
|---|---|
| Project Manager | This plan, API contract, acceptance criteria, README |
| Server-side developer | `backend/` (Java 25, Spring Boot 4.0.6, Maven, PostgreSQL, Flyway, Kafka) |
| Frontend developer | `frontend/` (React 18 + TypeScript + Vite, nginx in prod image) |
| Tester | Backend unit/integration tests (JUnit 5, Mockito, Testcontainers), frontend tests (Vitest + RTL), `docs/TEST_PLAN.md` |
| DevOps | Dockerfiles, `docker-compose.yml`, `Jenkinsfile`, `.dockerignore`, `.env.example` |

## Layout
```
order-management-system/
  backend/      Spring Boot app, package com.oms
  frontend/     React app
  docs/         PROJECT_PLAN.md, TEST_PLAN.md
  docker-compose.yml
  Jenkinsfile
  README.md
```

## Domain
- **Customer**: id (UUID), name, email (unique), createdAt
- **Product**: id (UUID), sku (unique), name, price (decimal 12,2), stockQuantity (int), createdAt
- **Order**: id (UUID), customerId, status, totalAmount, items[], createdAt, updatedAt
- **OrderItem**: id, productId, productName, quantity, unitPrice, lineTotal
- **OrderStatus**: `CREATED → CONFIRMED → SHIPPED → DELIVERED`; `CREATED|CONFIRMED → CANCELLED`. Other transitions → 409.
- Creating an order reserves stock (decrements); insufficient stock → 409. Cancelling restores stock.

## REST API (base `/api`, JSON, port 8080)
| Method | Path | Body | Success |
|---|---|---|---|
| GET | /api/customers | – | 200 Customer[] |
| POST | /api/customers | {name, email} | 201 Customer |
| GET | /api/customers/{id} | – | 200 / 404 |
| GET | /api/products | – | 200 Product[] |
| POST | /api/products | {sku, name, price, stockQuantity} | 201 Product |
| GET | /api/products/{id} | – | 200 / 404 |
| PUT | /api/products/{id} | {sku, name, price, stockQuantity} | 200 |
| GET | /api/orders?status=&customerId= | – | 200 Order[] (newest first) |
| POST | /api/orders | {customerId, items:[{productId, quantity}]} | 201 Order |
| GET | /api/orders/{id} | – | 200 / 404 |
| PATCH | /api/orders/{id}/status | {status} | 200 / 409 |
| DELETE | /api/orders/{id} | – | 204 (cancels; 409 if not cancellable) |

Errors: RFC 7807 `application/problem+json` with `title`, `status`, `detail`; validation 400 includes `errors: {field: message}`.
Health: `/actuator/health`. OpenAPI UI: `/swagger-ui.html`. CORS allows `http://localhost:5173` and `http://localhost:3000`.

### Order JSON
```json
{"id":"uuid","customerId":"uuid","customerName":"Ada","status":"CREATED","totalAmount":59.98,
 "items":[{"id":"uuid","productId":"uuid","productName":"Mouse","quantity":2,"unitPrice":29.99,"lineTotal":59.98}],
 "createdAt":"2026-12-03T10:00:00Z","updatedAt":"2026-12-03T10:00:00Z"}
```

## Kafka
- Topic `order-events` (key = orderId), JSON value:
  `{"eventId","eventType":"ORDER_CREATED|ORDER_STATUS_CHANGED|ORDER_CANCELLED","orderId","customerId","status","totalAmount","occurredAt"}`
- Published after the DB transaction commits (`@TransactionalEventListener(AFTER_COMMIT)`).
- A consumer (`order-notifications` group) logs events and stores them in an `order_event_log` table; exposed at GET `/api/orders/{id}/events`.

## Configuration (env vars)
`DB_URL` (default `jdbc:postgresql://localhost:5432/oms`), `DB_USERNAME`/`DB_PASSWORD` (`oms`/`oms`), `KAFKA_BOOTSTRAP_SERVERS` (`localhost:9092`).
Frontend: `VITE_API_BASE_URL` (default empty → relative `/api`; Vite dev proxy `/api` → `http://localhost:8080`; nginx in prod proxies `/api` → `backend:8080`).

## Ports (compose)
postgres 5432, kafka 9092 (KRaft, apache/kafka image, no ZooKeeper), kafka-ui 8085, backend 8080, frontend 3000.

## Acceptance criteria
1. `docker compose up --build` brings up the full stack; UI at http://localhost:3000.
2. User can create customers/products, place an order with multiple items, see it in the list, change status, cancel it.
3. Every order change produces a Kafka event visible in the order's event history.
4. `mvn verify` in backend and `npm test` / `npm run build` in frontend pass.
5. Jenkins pipeline: checkout → backend build & test → frontend build & test → docker images → (main branch) push & deploy via compose.
