package com.oms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.oms.support.TestcontainersConfiguration;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.testcontainers.junit.jupiter.Testcontainers;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * End-to-end test against real PostgreSQL (Flyway migrations + seed data) and Kafka (KRaft, apache/kafka image).
 * Skipped automatically when no Docker daemon is available; runs in CI via {@code mvn verify} (failsafe).
 */
@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class OrderFlowIT {

    static final String ADA = "11111111-1111-1111-1111-111111111111";
    static final String GRACE = "33333333-3333-3333-3333-333333333333";
    static final String MOUSE = "aaaaaaaa-0000-0000-0000-000000000001";
    static final String KEYBOARD = "aaaaaaaa-0000-0000-0000-000000000002";
    static final String MONITOR = "aaaaaaaa-0000-0000-0000-000000000003";

    @LocalServerPort
    int port;

    final JsonMapper json = JsonMapper.builder().build();
    RestClient http;

    record Res(int status, JsonNode body, String location, String contentType) {
    }

    @BeforeEach
    void setUp() {
        http = RestClient.builder().baseUrl("http://localhost:" + port).build();
    }

    private Res call(String method, String path, Object body) {
        var spec = http.method(org.springframework.http.HttpMethod.valueOf(method)).uri(path)
                .accept(MediaType.APPLICATION_JSON, MediaType.APPLICATION_PROBLEM_JSON);
        if (body != null) {
            spec = spec.contentType(MediaType.APPLICATION_JSON).body(json.writeValueAsString(body));
        }
        return spec.exchange((req, res) -> {
            HttpStatusCode code = res.getStatusCode();
            byte[] bytes = res.getBody().readAllBytes();
            JsonNode node = bytes.length == 0 ? null : json.readTree(bytes);
            MediaType ct = res.getHeaders().getContentType();
            return new Res(code.value(), node, res.getHeaders().getFirst("Location"),
                    ct == null ? null : ct.toString());
        });
    }

    private int stockOf(String productId) {
        Res r = call("GET", "/api/products/" + productId, null);
        assertThat(r.status()).isEqualTo(200);
        return r.body().get("stockQuantity").asInt();
    }

    private List<String> eventTypes(String orderId) {
        Res r = call("GET", "/api/orders/" + orderId + "/events", null);
        assertThat(r.status()).isEqualTo(200);
        return StreamSupport.stream(r.body().spliterator(), false)
                .map(n -> n.get("eventType").asString())
                .toList();
    }

    @Test
    void healthAndSeedData() {
        Res health = call("GET", "/actuator/health", null);
        assertThat(health.status()).isEqualTo(200);
        assertThat(health.body().get("status").asString()).isEqualTo("UP");

        Res customers = call("GET", "/api/customers", null);
        assertThat(customers.status()).isEqualTo(200);
        assertThat(customers.body().size()).isGreaterThanOrEqualTo(3);

        Res products = call("GET", "/api/products", null);
        assertThat(products.body().size()).isGreaterThanOrEqualTo(5);
    }

    @Test
    void fullOrderLifecycleWithStockAndKafkaEvents() {
        int mouseBefore = stockOf(MOUSE);
        int keyboardBefore = stockOf(KEYBOARD);

        // Create
        Res created = call("POST", "/api/orders", Map.of("customerId", ADA, "items", List.of(
                Map.of("productId", MOUSE, "quantity", 2),
                Map.of("productId", KEYBOARD, "quantity", 1))));
        assertThat(created.status()).isEqualTo(201);
        String orderId = created.body().get("id").asString();
        assertThat(created.location()).isEqualTo("/api/orders/" + orderId);
        assertThat(created.body().get("status").asString()).isEqualTo("CREATED");
        assertThat(created.body().get("customerName").asString()).isEqualTo("Ada Lovelace");
        assertThat(created.body().get("totalAmount").decimalValue()).isEqualByComparingTo("149.48");
        assertThat(created.body().get("items").size()).isEqualTo(2);
        assertThat(stockOf(MOUSE)).isEqualTo(mouseBefore - 2);
        assertThat(stockOf(KEYBOARD)).isEqualTo(keyboardBefore - 1);

        // Appears in list + filters
        Res list = call("GET", "/api/orders?status=CREATED&customerId=" + ADA, null);
        assertThat(StreamSupport.stream(list.body().spliterator(), false).map(n -> n.get("id").asString()))
                .contains(orderId);

        // Valid transition
        Res confirmed = call("PATCH", "/api/orders/" + orderId + "/status", Map.of("status", "CONFIRMED"));
        assertThat(confirmed.status()).isEqualTo(200);
        assertThat(confirmed.body().get("status").asString()).isEqualTo("CONFIRMED");

        // Invalid transition -> 409 problem+json
        Res invalid = call("PATCH", "/api/orders/" + orderId + "/status", Map.of("status", "DELIVERED"));
        assertThat(invalid.status()).isEqualTo(409);
        assertThat(invalid.contentType()).startsWith("application/problem+json");
        assertThat(invalid.body().get("title").asString()).isEqualTo("Conflict");

        // Cancel restores stock
        Res cancelled = call("DELETE", "/api/orders/" + orderId, null);
        assertThat(cancelled.status()).isEqualTo(204);
        assertThat(call("GET", "/api/orders/" + orderId, null).body().get("status").asString())
                .isEqualTo("CANCELLED");
        assertThat(stockOf(MOUSE)).isEqualTo(mouseBefore);
        assertThat(stockOf(KEYBOARD)).isEqualTo(keyboardBefore);

        // Cancelling twice -> 409
        assertThat(call("DELETE", "/api/orders/" + orderId, null).status()).isEqualTo(409);

        // Every change produced a Kafka event that the consumer stored, in order
        await().atMost(Duration.ofSeconds(30)).pollInterval(Duration.ofMillis(500)).untilAsserted(() ->
                assertThat(eventTypes(orderId))
                        .containsExactly("ORDER_CREATED", "ORDER_STATUS_CHANGED", "ORDER_CANCELLED"));

        Res events = call("GET", "/api/orders/" + orderId + "/events", null);
        JsonNode first = events.body().get(0);
        assertThat(first.get("orderId").asString()).isEqualTo(orderId);
        assertThat(first.get("customerId").asString()).isEqualTo(ADA);
        assertThat(first.get("status").asString()).isEqualTo("CREATED");
        assertThat(first.get("totalAmount").decimalValue()).isEqualByComparingTo("149.48");
        assertThat(first.hasNonNull("eventId")).isTrue();
        assertThat(first.hasNonNull("occurredAt")).isTrue();
        assertThat(first.hasNonNull("receivedAt")).isTrue();
        assertThat(events.body().get(2).get("status").asString()).isEqualTo("CANCELLED");
    }

    @Test
    void shippedOrderCannotBeCancelledAndDeliveredIsTerminal() {
        Res created = call("POST", "/api/orders", Map.of("customerId", GRACE,
                "items", List.of(Map.of("productId", MOUSE, "quantity", 1))));
        String id = created.body().get("id").asString();
        int afterCreate = stockOf(MOUSE);

        for (String s : List.of("CONFIRMED", "SHIPPED")) {
            assertThat(call("PATCH", "/api/orders/" + id + "/status", Map.of("status", s)).status()).isEqualTo(200);
        }
        assertThat(call("DELETE", "/api/orders/" + id, null).status()).isEqualTo(409);
        assertThat(stockOf(MOUSE)).isEqualTo(afterCreate);
        assertThat(call("PATCH", "/api/orders/" + id + "/status", Map.of("status", "DELIVERED")).status())
                .isEqualTo(200);
        assertThat(call("PATCH", "/api/orders/" + id + "/status", Map.of("status", "CANCELLED")).status())
                .isEqualTo(409);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(eventTypes(id)).hasSize(4));
    }

    @Test
    void insufficientStockIs409AndLeavesStockUnchanged() {
        int before = stockOf(MONITOR);
        Res r = call("POST", "/api/orders", Map.of("customerId", ADA, "items", List.of(
                Map.of("productId", MOUSE, "quantity", 1),
                Map.of("productId", MONITOR, "quantity", before + 1))));
        assertThat(r.status()).isEqualTo(409);
        assertThat(r.contentType()).startsWith("application/problem+json");
        assertThat(r.body().get("detail").asString()).contains("Insufficient stock");
        assertThat(stockOf(MONITOR)).isEqualTo(before);
    }

    @Test
    void validationAndNotFoundErrors() {
        Res invalid = call("POST", "/api/orders", Map.of("items", List.of()));
        assertThat(invalid.status()).isEqualTo(400);
        assertThat(invalid.body().get("errors").has("customerId")).isTrue();

        Res unknownCustomer = call("POST", "/api/orders", Map.of("customerId", UUID.randomUUID().toString(),
                "items", List.of(Map.of("productId", MOUSE, "quantity", 1))));
        assertThat(unknownCustomer.status()).isEqualTo(404);

        Res unknownProduct = call("POST", "/api/orders", Map.of("customerId", ADA,
                "items", List.of(Map.of("productId", UUID.randomUUID().toString(), "quantity", 1))));
        assertThat(unknownProduct.status()).isEqualTo(404);

        assertThat(call("GET", "/api/orders/" + UUID.randomUUID(), null).status()).isEqualTo(404);
        assertThat(call("GET", "/api/orders/" + UUID.randomUUID() + "/events", null).status()).isEqualTo(404);
    }

    @Test
    void customerAndProductCrudWithDuplicates() {
        String email = "it-" + UUID.randomUUID() + "@example.com";
        Res c = call("POST", "/api/customers", Map.of("name", "IT User", "email", email.toUpperCase()));
        assertThat(c.status()).isEqualTo(201);
        assertThat(c.body().get("email").asString()).isEqualTo(email);
        assertThat(call("POST", "/api/customers", Map.of("name", "Again", "email", email)).status()).isEqualTo(409);

        String sku = "IT-" + UUID.randomUUID().toString().substring(0, 8);
        Res p = call("POST", "/api/products", Map.of("sku", sku, "name", "Thing", "price", 1.50, "stockQuantity", 3));
        assertThat(p.status()).isEqualTo(201);
        String pid = p.body().get("id").asString();
        assertThat(call("POST", "/api/products", Map.of("sku", sku, "name", "Dup", "price", 1, "stockQuantity", 1))
                .status()).isEqualTo(409);
        Res updated = call("PUT", "/api/products/" + pid,
                Map.of("sku", sku, "name", "Thing v2", "price", 2.25, "stockQuantity", 9));
        assertThat(updated.status()).isEqualTo(200);
        assertThat(updated.body().get("name").asString()).isEqualTo("Thing v2");
        assertThat(call("PUT", "/api/products/" + pid,
                Map.of("sku", "MOUSE-001", "name", "x", "price", 1, "stockQuantity", 1)).status()).isEqualTo(409);
    }

    @Test
    void concurrentOrdersNeverOversellStock() throws Exception {
        String sku = "RACE-" + UUID.randomUUID().toString().substring(0, 8);
        String pid = call("POST", "/api/products", Map.of("sku", sku, "name", "Limited", "price", 5,
                "stockQuantity", 3)).body().get("id").asString();

        int attempts = 8;
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            tasks.add(() -> call("POST", "/api/orders", Map.of("customerId", ADA,
                    "items", List.of(Map.of("productId", pid, "quantity", 1)))).status());
        }
        List<Integer> statuses = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(attempts)) {
            for (Future<Integer> f : pool.invokeAll(tasks)) {
                statuses.add(f.get());
            }
        }
        assertThat(statuses).filteredOn(s -> s == 201).hasSize(3);
        assertThat(statuses).filteredOn(s -> s == 409).hasSize(attempts - 3);
        assertThat(stockOf(pid)).isZero();
    }
}
