package com.oms.bdd;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.stream.StreamSupport;
import tools.jackson.databind.JsonNode;

public class OrderSteps {

    /** Status path from CREATED used to put an order into a given state via the API. */
    private static final Map<String, List<String>> PATH_TO = Map.of(
            "CREATED", List.of(),
            "CONFIRMED", List.of("CONFIRMED"),
            "SHIPPED", List.of("CONFIRMED", "SHIPPED"),
            "DELIVERED", List.of("CONFIRMED", "SHIPPED", "DELIVERED"),
            "CANCELLED", List.of("CANCELLED"));

    private final ApiClient api;
    private final ScenarioContext ctx;

    public OrderSteps(ApiClient api, ScenarioContext ctx) {
        this.api = api;
        this.ctx = ctx;
    }

    private void placeOrder(String email, List<Map<String, Object>> items) {
        ApiResponse r = api.post("/api/orders", Map.of("customerId", ctx.customerId(email), "items", items));
        ctx.setLastResponse(r);
        if (r.status() == 201) {
            ctx.setCurrentOrderId(r.body().get("id").asString());
        }
    }

    @When("customer {string} places an order for:")
    public void customerPlacesAnOrderFor(String email, DataTable table) {
        List<Map<String, Object>> items = table.asMaps().stream()
                .map(row -> Map.<String, Object>of("productId", ctx.productId(row.get("sku")),
                        "quantity", Integer.parseInt(row.get("quantity").trim())))
                .toList();
        placeOrder(email, items);
    }

    @Given("customer {string} has placed an order for {int} {string}")
    public void customerHasPlacedAnOrderFor(String email, int quantity, String sku) {
        placeOrder(email, List.of(Map.of("productId", ctx.productId(sku), "quantity", quantity)));
        assertThat(ctx.lastResponse().status()).as("order setup").isEqualTo(201);
    }

    @Given("the order has been moved to status {string}")
    public void theOrderHasBeenMovedToStatus(String status) {
        for (String step : PATH_TO.get(status)) {
            iChangeTheOrderStatusTo(step);
            assertThat(ctx.lastResponse().status()).as("transition setup to %s", step).isEqualTo(200);
        }
    }

    @When("I change the order status to {string}")
    public void iChangeTheOrderStatusTo(String status) {
        ctx.setLastResponse(api.patch("/api/orders/" + ctx.currentOrderId() + "/status", Map.of("status", status)));
    }

    @When("I cancel the order")
    public void iCancelTheOrder() {
        ctx.setLastResponse(api.delete("/api/orders/" + ctx.currentOrderId()));
    }

    @Then("the order status is {string}")
    public void theOrderStatusIs(String status) {
        assertThat(ctx.lastResponse().body().get("status").asString()).isEqualTo(status);
    }

    @Then("the stored order status is {string}")
    public void theStoredOrderStatusIs(String status) {
        ApiResponse r = api.get("/api/orders/" + ctx.currentOrderId());
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().get("status").asString()).isEqualTo(status);
    }

    @Then("the order total is {bigdecimal}")
    public void theOrderTotalIs(BigDecimal total) {
        assertThat(ctx.lastResponse().body().get("totalAmount").decimalValue()).isEqualByComparingTo(total);
    }

    @Then("the order has {int} items")
    public void theOrderHasItems(int count) {
        assertThat(ctx.lastResponse().body().get("items").size()).isEqualTo(count);
    }

    @Then("the order line for {string} has quantity {int} and line total {bigdecimal}")
    public void theOrderLineFor(String sku, int quantity, BigDecimal lineTotal) {
        String productId = ctx.productId(sku);
        JsonNode line = StreamSupport.stream(ctx.lastResponse().body().get("items").spliterator(), false)
                .filter(n -> n.get("productId").asString().equals(productId))
                .findFirst()
                .orElseThrow(() -> new AssertionError("No order line for " + sku));
        assertThat(line.get("quantity").asInt()).isEqualTo(quantity);
        assertThat(line.get("lineTotal").decimalValue()).isEqualByComparingTo(lineTotal);
    }

    @Then("within {int} seconds the order event history contains:")
    public void withinSecondsTheOrderEventHistoryContains(int seconds, DataTable table) {
        List<String> expected = table.asMaps().stream()
                .map(row -> row.get("eventType") + "/" + row.get("status"))
                .toList();
        String orderId = ctx.currentOrderId();
        await().atMost(Duration.ofSeconds(seconds)).pollInterval(Duration.ofMillis(500)).untilAsserted(() -> {
            ApiResponse r = api.get("/api/orders/" + orderId + "/events");
            assertThat(r.status()).isEqualTo(200);
            List<String> actual = StreamSupport.stream(r.body().spliterator(), false)
                    .map(n -> n.get("eventType").asString() + "/" + n.get("status").asString())
                    .toList();
            assertThat(actual).containsExactlyElementsOf(expected);
        });
    }
}
