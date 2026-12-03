package com.oms.bdd;

import com.oms.support.TestcontainersConfiguration;
import io.cucumber.spring.CucumberContextConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;

/** One Spring context (real HTTP server on a random port + Postgres + Kafka containers) for all scenarios. */
@CucumberContextConfiguration
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import({TestcontainersConfiguration.class, ApiClient.class, ScenarioContext.class})
public class CucumberSpringConfiguration {
}
