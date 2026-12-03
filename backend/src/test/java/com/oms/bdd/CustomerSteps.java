package com.oms.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.Map;
import java.util.stream.StreamSupport;

public class CustomerSteps {

    private final ApiClient api;
    private final ScenarioContext ctx;

    public CustomerSteps(ApiClient api, ScenarioContext ctx) {
        this.api = api;
        this.ctx = ctx;
    }

    @When("I register a customer named {string} with email {string}")
    public void iRegisterACustomer(String name, String email) {
        ApiResponse r = api.post("/api/customers", Map.of("name", name, "email", email));
        ctx.setLastResponse(r);
        if (r.status() == 201) {
            ctx.rememberCustomer(r.body().get("email").asString(), r.body().get("id").asString());
        }
    }

    @Given("a customer named {string} with email {string} exists")
    public void aCustomerExists(String name, String email) {
        iRegisterACustomer(name, email);
        assertThat(ctx.lastResponse().status()).as("customer setup").isEqualTo(201);
    }

    @Then("the customer email is {string}")
    public void theCustomerEmailIs(String email) {
        assertThat(ctx.lastResponse().body().get("email").asString()).isEqualTo(email);
    }

    @Then("the customer list contains {string}")
    public void theCustomerListContains(String email) {
        ApiResponse list = api.get("/api/customers");
        assertThat(list.status()).isEqualTo(200);
        assertThat(StreamSupport.stream(list.body().spliterator(), false).map(n -> n.get("email").asString()))
                .contains(email);
    }
}
