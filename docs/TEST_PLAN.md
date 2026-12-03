# Order Management System: Test Plan

Owner: Tester (QA). Contract under test: `docs/PROJECT_PLAN.md`.

## 1. Scope

**In scope**
- Backend REST API: customers, products, orders, order status lifecycle, the event history endpoint, RFC 7807 errors, validation, and CORS.
- Business rules: totals and line totals, stock reservation and restoration, rejection of overselling (including under concurrent requests), allowed and forbidden status transitions.
- Kafka: events published after commit, consumed by `order-notifications`, stored in `order_event_log`, and exposed at `GET /api/orders/{id}/events`.
- Frontend (React): API client, status rules, and every page (dashboard, orders list and filter, new order, order detail, products, customers).
- Acceptance criteria 1–5, run by hand against `docker compose`.

**Out of scope**
- Load and performance testing. A small concurrency check is included.
- Security and penetration testing.
- Cross-browser testing.
- The Jenkins pipeline itself. It is only checked for the reports it consumes.

## 2. Test levels

| Level | Tooling | Location | Runs in |
|---|---|---|---|
| Unit (domain + services) | JUnit 6, Mockito, AssertJ | `backend/src/test/java/**/*Test.java` | surefire (`mvn test`) |
| Web slice (controllers) | `@WebMvcTest` + MockMvc + `@MockitoBean` | `*ControllerTest.java` | surefire |
| Integration (API + real infra) | `@SpringBootTest(RANDOM_PORT)`, Testcontainers Postgres 16 + Kafka (KRaft), `@ServiceConnection`, RestClient, Awaitility | `backend/src/test/java/com/oms/OrderFlowIT.java` | failsafe (`mvn verify`) |
| BDD acceptance (Cucumber) | Cucumber 7.34.9 on the JUnit Platform, cucumber-spring, same Testcontainers setup | `src/test/resources/features/*.feature`, glue in `com.oms.bdd` | failsafe (`CucumberIT` suite) |
| Frontend component | Vitest 4 + Testing Library + user-event (jsdom); `fetch` mocked with `vi.spyOn(globalThis,'fetch')` | `frontend/src/**/*.test.ts(x)` | `npm test` |
| Manual E2E | Browser + curl against `docker compose up --build` | checklist in §6 | by hand, before release |

### 2.1 Backend unit tests (surefire): 87 tests

| Class | # | Covers |
|---|---|---|
| `OrderServiceTest` (nested Create / ChangeStatus / Queries) | 23 | Totals and line totals; stock decrement; merging duplicate lines; exact stock allowed; insufficient stock → `ConflictException` with nothing saved or published; unknown product or customer → `NotFoundException`; 3 valid and 8 invalid transitions; PATCH to CANCELLED restores stock; cancel restores stock for every item; cancelling a SHIPPED order → 409 with stock untouched; `ORDER_CREATED` / `ORDER_STATUS_CHANGED` / `ORDER_CANCELLED` event payloads; filter delegation |
| `OrderStatusTest` (already existed) | 16 | State machine |
| `ProductServiceTest` / `ProductTest` | 5 / 3 | Duplicate SKU on create and update, trimming, 404; reserve and restore stock rules |
| `CustomerServiceTest` | 3 | Duplicate email (case-insensitive), email normalisation, 404 |
| `OrderEventLogServiceTest` / `OrderEventConsumerTest` | 2 / 2 | Idempotent event storage; JSON wire format round-trip (Jackson 3); malformed messages skipped |
| `OrderControllerTest` | 20 | 201 + `Location`; 400 with `errors` map (including nested `items[0].quantity`); malformed JSON; bad UUID or enum → 400; 404 and 409 as `application/problem+json`; 500 does not leak the exception message; PATCH and DELETE (204); `/events`, including 404 for an unknown order; CORS preflight |
| `ProductControllerTest` | 7 | 201 + `Location`; field errors for sku, name, price, stockQuantity, and price with too many decimals; 409; 404; PUT |
| `CustomerControllerTest` | 6 | 201 + `Location`; 400 with `errors`; 409, including from `DataIntegrityViolationException`; 404 |

### 2.2 Backend integration tests (`OrderFlowIT`, failsafe): 7 tests
These run against real PostgreSQL (Flyway migrations and seed data) and Kafka.
- Health and seed data.
- **Full lifecycle:** create (totals, `Location`, stock decremented) → list filter → CONFIRMED → invalid transition returns 409 problem+json → cancel (204) restores stock → second cancel returns 409. Awaitility then waits until `/events` contains exactly `ORDER_CREATED, ORDER_STATUS_CHANGED, ORDER_CANCELLED` with the right fields.
- A shipped order cannot be cancelled, and DELIVERED is a terminal state. All 4 events arrive.
- Insufficient stock on the second line → 409, and the stock of every line is left unchanged (rollback).
- Validation errors, unknown customer, product, or order → 400 / 404.
- Customer and product CRUD, including duplicate email and SKU → 409.
- **Concurrency:** 8 parallel orders for a product with stock 3 → exactly 3 succeed (201), 5 are rejected (409), and final stock is 0. This exercises the `PESSIMISTIC_WRITE` lock.

The Testcontainers config is shared in `com.oms.support.TestcontainersConfiguration`. `OrderFlowIT` is annotated `@Testcontainers(disabledWithoutDocker = true)`, so it skips when no Docker daemon is available.

### 2.3 Cucumber BDD acceptance tests: 25 scenarios, 3 features

| Feature | Scenarios |
|---|---|
| `customers.feature` | Register a customer (email normalised, appears in list); duplicate email → 409; invalid data → 400 with field errors |
| `products.feature` | Create; duplicate SKU → 409; invalid data → 400 with field errors (sku, price, stockQuantity); update price and stock |
| `orders.feature` | Place an order with multiple items (total, lines, stock); insufficient stock → 409 with stock unchanged; full lifecycle CREATED→CONFIRMED→SHIPPED→DELIVERED; **Scenario Outline** with 5 allowed and 6 rejected transitions; invalid-transition problem detail; cancel restores stock; a shipped order cannot be cancelled; Kafka events appear in the order event history (Awaitility, 30 s) |

Design:
- `CucumberSpringConfiguration` is a `@CucumberContextConfiguration` + `@SpringBootTest(RANDOM_PORT)` class that imports the shared `TestcontainersConfiguration`.
- `ApiClient` makes real HTTP calls with `RestClient` and never throws on 4xx/5xx.
- `ScenarioContext` is the `@ScenarioScope` world object. It holds the last response and the ids of customers, products, and the current order.
- Step classes: `CommonSteps`, `CustomerSteps`, `ProductSteps`, `OrderSteps`.
- `DatabaseCleanupHooks` has a `@Before` hook that truncates all business tables (seed data included), so every scenario is independent and creates its own data.
- The runner is `com.oms.bdd.CucumberIT`: `@Suite @IncludeEngines("cucumber") @SelectClasspathResource("features")`. Glue and plugins are set in `src/test/resources/junit-platform.properties`.
- Reports are written to `backend/target/cucumber-reports/`: `cucumber.html`, `cucumber.json`, and `cucumber-junit.xml`. The suite also shows up in `target/failsafe-reports/TEST-com.oms.bdd.CucumberIT.xml`.
- Feature files never run twice. Surefire excludes the `cucumber` and `junit-platform-suite` engines, and `cucumber.junit-platform.discovery.as-root-engine=false` means they only run through the `CucumberIT` suite.

### 2.4 Frontend tests (Vitest): 58 tests, 9 files

| File | # | Covers |
|---|---|---|
| `api/client.test.ts` | 9 | Success + Accept header; JSON body + Content-Type; query building; PATCH body and URL encoding; problem+json → `ApiError` with `fieldErrors`; non-JSON error; network error → status 0; 204 → undefined |
| `utils/orderStatus.test.ts` / `utils/format.test.ts` | 14 / 5 | Transition table, cancellable states, labels; formatting |
| `pages/NewOrderPage.test.tsx` | 6 | Adding and removing lines; live line totals and order total; out-of-stock option disabled; over-stock warning; client validation (customer, product, duplicates, quantity) with no POST sent; exact POST payload (empty lines ignored) then navigation to the detail page; 409 shown in an alert; empty state |
| `pages/OrderDetailPage.test.tsx` | 10 | Items, total, badge, event timeline; only the allowed action buttons for each of the 5 statuses; Confirm → PATCH `{status:"CONFIRMED"}` with events reloaded; Cancel order → DELETE showing the cancelled state; 409 alert; 404 "Order not found" |
| `pages/OrdersPage.test.tsx` | 4 | Status chip filter → `?status=SHIPPED`; filter read from URL; select; unknown status ignored; error + Retry |
| `pages/ProductsPage.test.tsx` | 6 | List; client validation; create + reload; **server field errors mapped onto the matching inputs** (`price-error`, `sku-error`); 409; edit via PUT |
| `pages/DashboardPage.test.tsx` | 2 | `count-TOTAL` / `count-<STATUS>`; non-cancelled revenue; links; empty state |
| `pages/CustomersPage.test.tsx` | 2 | Validation; create + reload; duplicate email 409 |

Shared helpers live in `src/test/utils.tsx`: `mockFetch` (route map → `Response`), `renderAt` (`MemoryRouter` + `AppRoutes`), and fixtures.

## 3. How to run

```bash
# Backend: unit + slice (surefire), then integration + Cucumber (failsafe), then JaCoCo report.
# Docker must be running for OrderFlowIT and CucumberIT (Testcontainers).
cd backend && mvn -B verify
mvn -B test                                      # unit/slice only, no Docker needed
mvn -B verify -Dit.test=CucumberIT               # only the Cucumber suite (plus unit tests)

# Frontend
cd frontend && npm test && npm run build         # JUnit XML: frontend/test-results/junit.xml
```

Reports:
- `backend/target/surefire-reports`, `backend/target/failsafe-reports`
- `backend/target/site/jacoco/index.html` (merged unit + IT coverage)
- `backend/target/cucumber-reports/cucumber.html`
- `frontend/test-results/junit.xml`

## 4. Coverage

JaCoCo runs `prepare-agent` (surefire) and `prepare-agent-integration` (failsafe), merges the two in `post-integration-test`, and writes the report in `verify` to `target/site/jacoco/` (`jacoco.xml`, `jacoco.csv`, HTML). The plugin is declared before failsafe, so the report is still produced when ITs fail.

Last run, merged unit + IT + Cucumber:

| Metric | Coverage |
|---|---|
| Line | 95.7 % (355/371) |
| Branch | 90.7 % (49/54) |
| Instruction | 94.0 % |

The frontend has no coverage tool installed; `@vitest/coverage-v8` was not added, to avoid new dependencies. Every page, the API client, and the utils have tests.

## 5. Results (last run)

| Suite | Tests | Pass | Fail | Skip |
|---|---|---|---|---|
| Backend surefire (unit + slice) | 87 | 87 | 0 | 0 |
| Backend failsafe: `OrderFlowIT` | 7 | 7 | 0 | 0 |
| Backend failsafe: `CucumberIT` (25 scenarios / 126 steps) | 25 | 25 | 0 | 0 |
| Frontend Vitest | 58 | 58 | 0 | 0 |
| `npm run build` (tsc + vite) | n/a | OK | | |

## 6. Manual E2E checklist (`docker compose up --build`)

| # | Acceptance criterion | Steps | Expected |
|---|---|---|---|
| 1 | Stack starts | `docker compose up --build`; `docker compose ps` | postgres, kafka, kafka-ui, backend, frontend all healthy. `http://localhost:8080/actuator/health` returns UP; UI at `http://localhost:3000` (**see D-01**) |
| 2a | Create customer | Customers → Add customer (try a duplicate email as well) | Customer appears in list; duplicate shows a 409 alert |
| 2b | Create product | Products → New product (try a duplicate SKU and a negative price as well) | Product appears; field errors are shown inline |
| 2c | Place multi-item order | New order → 2+ products → Place order | Redirect to detail page; total = sum of lines; stock reduced on the Products page |
| 2d | Over-stock | Order more than the available stock | Inline warning, then a 409 alert on submit |
| 2e | List and filter | Orders → status chips | Newest first; filter works; dashboard counts match |
| 2f | Status change | Detail → Confirm → Mark shipped → Mark delivered | Only valid buttons are shown at each step |
| 2g | Cancel | New order → Cancel order | Status Cancelled; stock restored |
| 3 | Kafka events | Detail → Event history → Refresh; Kafka UI at :8085, topic `order-events` | One event per change, in order; the message key is the order id |
| 4 | Build/test | `mvn verify`, `npm test`, `npm run build` | All green |
| 5 | Pipeline | Run Jenkins on a branch, then on `main` | Stages pass; JUnit, JaCoCo, and Cucumber reports published; push and deploy only on `main` |
| – | API docs / CORS | `http://localhost:8080/swagger-ui.html`; dev UI on :5173 | Swagger loads; no CORS errors |

## 7. Defect log

| ID | Severity | Area | Description | Status |
|---|---|---|---|---|
| D-01 | **Critical** | `docker-compose.yml` (DevOps) | `apache/kafka:3.9.0` crashes at startup with `advertised.listeners cannot use the nonroutable meta-address 0.0.0.0` (KAFKA-18281). In 3.9.0, KRaft combined mode copies `CONTROLLER://0.0.0.0:9093` from `KAFKA_LISTENERS` into the advertised listeners when they don't list it. Reproduced with the exact compose environment: 3.9.0 exits with code 1, 3.9.1 starts fine. This breaks AC1/AC3: the backend has no Kafka, so no events are recorded. **Fix:** change the image to `apache/kafka:3.9.1` (or newer). Not edited by QA because the file is owned by DevOps. | Fixed (image bumped to 3.9.1) |
| D-02 | Major (test infra) | Testcontainers | The same Kafka bug breaks `KafkaContainer("apache/kafka:3.9.0")`. The tests now use `apache/kafka:3.9.1` in `TestcontainersConfiguration`. | Fixed (tests) |
| D-03 | Minor (testability) | `config/WebConfig` + `OmsProperties` | `OmsProperties` is only registered through `@ConfigurationPropertiesScan` on the application class. `@WebMvcTest` slices don't honour that scan, so `WebConfig` fails to start in slices. Worked around with `WebSliceTestConfig` (`@EnableConfigurationProperties(OmsProperties.class)`). Optional app change: put `@EnableConfigurationProperties(OmsProperties.class)` on `WebConfig`. | Worked around |
| D-04 | Minor (CI) | `frontend/vite.config.ts` | The Jenkinsfile collects `frontend/test-results/**/*.xml`, but Vitest wrote no JUnit XML, so no frontend results were published. Added `reporters: ['default','junit']` with `outputFile.junit = 'test-results/junit.xml'`, and `test-results/` to `.gitignore`. | Fixed |
| D-05 | Minor (UX) | `OrderDetailPage` | Events arrive asynchronously through Kafka. The page reloads events right after an action, so the newest event usually needs a manual "Refresh". The page tells the user this, but it could poll briefly instead. | Observation |
| D-06 | Info | `ProductService.update` | PUT replaces `stockQuantity` absolutely. An edit made from a stale form can overwrite a reservation made in the meantime, which is a lost update. Acceptable for an admin screen; consider optimistic locking (`@Version`). | Observation |

No functional defects were found in the backend service, controller, or Kafka code, or in the frontend pages. Every contract rule tested passes, including concurrent stock reservation.

## 8. Not covered / risks
- The Jenkins pipeline and Docker images. The manual checklist covers them.
- Kafka outage behaviour. The publisher logs and swallows errors, so events produced while Kafka is down are lost (there is no outbox). This is by design and has no automated test.
- Browser-level E2E (Playwright or Cypress) is not automated.
- Frontend code coverage is not measured.
