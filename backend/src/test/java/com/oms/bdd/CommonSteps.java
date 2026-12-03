package com.oms.bdd;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Then;
import java.util.Arrays;

public class CommonSteps {

    private final ScenarioContext ctx;

    public CommonSteps(ScenarioContext ctx) {
        this.ctx = ctx;
    }

    @Then("the response status is {int}")
    public void theResponseStatusIs(int status) {
        ApiResponse r = ctx.lastResponse();
        assertThat(r.status()).as("HTTP status (body: %s)", r.body()).isEqualTo(status);
    }

    @Then("the response has a Location header")
    public void theResponseHasALocationHeader() {
        ApiResponse r = ctx.lastResponse();
        assertThat(r.location()).isNotBlank().endsWith(r.body().get("id").asString());
    }

    @Then("the response is a problem with title {string}")
    public void theResponseIsAProblemWithTitle(String title) {
        ApiResponse r = ctx.lastResponse();
        assertThat(r.contentType()).startsWith("application/problem+json");
        assertThat(r.body().get("title").asString()).isEqualTo(title);
        assertThat(r.body().get("status").asInt()).isEqualTo(r.status());
    }

    @Then("the problem detail contains {string}")
    public void theProblemDetailContains(String text) {
        assertThat(ctx.lastResponse().body().get("detail").asString()).contains(text);
    }

    @Then("the response has field errors for {string}")
    public void theResponseHasFieldErrorsFor(String fields) {
        ApiResponse r = ctx.lastResponse();
        assertThat(r.contentType()).startsWith("application/problem+json");
        for (String field : Arrays.stream(fields.split(",")).map(String::trim).toList()) {
            assertThat(r.body().path("errors").hasNonNull(field)).as("errors.%s in %s", field, r.body()).isTrue();
        }
    }
}
