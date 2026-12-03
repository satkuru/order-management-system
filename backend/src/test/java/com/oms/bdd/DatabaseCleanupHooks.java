package com.oms.bdd;

import io.cucumber.java.Before;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Makes scenarios independent: wipes all business tables before each scenario. Seed data (V2 migration) is
 * removed as well, so every scenario creates exactly the customers/products it needs.
 */
public class DatabaseCleanupHooks {

    private final JdbcTemplate jdbc;

    public DatabaseCleanupHooks(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Before(order = 0)
    public void cleanDatabase() {
        jdbc.execute("TRUNCATE TABLE order_event_log, order_items, orders, products, customers CASCADE");
    }
}
