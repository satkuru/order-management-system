package com.oms.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

public class ProductSteps {

    private final ApiClient api;
    private final ScenarioContext ctx;

    public ProductSteps(ApiClient api, ScenarioContext ctx) {
        this.api = api;
        this.ctx = ctx;
    }

    private static Map<String, Object> body(String sku, String name, BigDecimal price, int stock) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("sku", sku);
        m.put("name", name);
        m.put("price", price);
        m.put("stockQuantity", stock);
        return m;
    }

    @When("I create a product with SKU {string}, name {string}, price {bigdecimal} and stock {int}")
    public void iCreateAProduct(String sku, String name, BigDecimal price, int stock) {
        ApiResponse r = api.post("/api/products", body(sku, name, price, stock));
        ctx.setLastResponse(r);
        if (r.status() == 201) {
            ctx.rememberProduct(sku, r.body().get("id").asString());
        }
    }

    @Given("a product with SKU {string}, name {string}, price {bigdecimal} and stock {int} exists")
    public void aProductExists(String sku, String name, BigDecimal price, int stock) {
        iCreateAProduct(sku, name, price, stock);
        assertThat(ctx.lastResponse().status()).as("product setup").isEqualTo(201);
    }

    @Given("the following products exist:")
    public void theFollowingProductsExist(DataTable table) {
        for (Map<String, String> row : table.asMaps()) {
            aProductExists(row.get("sku"), row.get("name"), new BigDecimal(row.get("price").trim()),
                    Integer.parseInt(row.get("stock").trim()));
        }
    }

    @When("I update product {string} to name {string}, price {bigdecimal} and stock {int}")
    public void iUpdateProduct(String sku, String name, BigDecimal price, int stock) {
        ctx.setLastResponse(api.put("/api/products/" + ctx.productId(sku), body(sku, name, price, stock)));
    }

    @Then("the stock of product {string} is {int}")
    public void theStockOfProductIs(String sku, int expected) {
        ApiResponse r = api.get("/api/products/" + ctx.productId(sku));
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body().get("stockQuantity").asInt()).as("stock of %s", sku).isEqualTo(expected);
    }
}
