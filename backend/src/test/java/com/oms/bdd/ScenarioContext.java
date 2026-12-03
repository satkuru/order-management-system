package com.oms.bdd;

import io.cucumber.spring.ScenarioScope;
import java.util.HashMap;
import java.util.Map;

/** Per-scenario "world": the last response and ids of entities created during the scenario. */
@ScenarioScope
public class ScenarioContext {

    private ApiResponse lastResponse;
    private String currentOrderId;
    private final Map<String, String> productIdsBySku = new HashMap<>();
    private final Map<String, String> customerIdsByEmail = new HashMap<>();

    public ApiResponse lastResponse() {
        if (lastResponse == null) {
            throw new IllegalStateException("No request has been made in this scenario");
        }
        return lastResponse;
    }

    public void setLastResponse(ApiResponse response) {
        this.lastResponse = response;
    }

    public String currentOrderId() {
        if (currentOrderId == null) {
            throw new IllegalStateException("No order has been placed in this scenario");
        }
        return currentOrderId;
    }

    public void setCurrentOrderId(String id) {
        this.currentOrderId = id;
    }

    public void rememberProduct(String sku, String id) {
        productIdsBySku.put(sku, id);
    }

    public String productId(String sku) {
        String id = productIdsBySku.get(sku);
        if (id == null) {
            throw new IllegalStateException("Unknown product SKU in scenario: " + sku);
        }
        return id;
    }

    public void rememberCustomer(String email, String id) {
        customerIdsByEmail.put(email.toLowerCase(), id);
    }

    public String customerId(String email) {
        String id = customerIdsByEmail.get(email.toLowerCase());
        if (id == null) {
            throw new IllegalStateException("Unknown customer email in scenario: " + email);
        }
        return id;
    }
}
