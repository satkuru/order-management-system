package com.oms.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Real PostgreSQL + Kafka (KRaft, apache/kafka) for integration and BDD tests. Postgres matches docker-compose.yml; Kafka uses 3.9.1 because 3.9.0 fails
 * under Testcontainers (KAFKA-18281: controller listener advertised as 0.0.0.0).
 * Spring Boot starts the containers and wires datasource/Kafka properties via {@link ServiceConnection}.
 * Shared by {@code OrderFlowIT} and the Cucumber suite ({@code com.oms.bdd}).
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:16-alpine");
    }

    @Bean
    @ServiceConnection
    KafkaContainer kafkaContainer() {
        return new KafkaContainer("apache/kafka:3.9.1");
    }
}
