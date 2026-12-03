package com.oms;

import com.oms.customer.Customer;
import com.oms.order.Order;
import com.oms.order.OrderItem;
import com.oms.product.Product;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.test.util.ReflectionTestUtils;

/** Builders for entities whose ids/timestamps are normally assigned by JPA. */
public final class TestFixtures {

    public static final UUID CUSTOMER_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    public static final UUID MOUSE_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000001");
    public static final UUID KEYBOARD_ID = UUID.fromString("aaaaaaaa-0000-0000-0000-000000000002");

    private TestFixtures() {
    }

    public static Customer customer(UUID id, String name, String email) {
        Customer c = new Customer(name, email);
        ReflectionTestUtils.setField(c, "id", id);
        ReflectionTestUtils.setField(c, "createdAt", Instant.parse("2026-12-03T10:00:00Z"));
        return c;
    }

    public static Customer ada() {
        return customer(CUSTOMER_ID, "Ada Lovelace", "ada@example.com");
    }

    public static Product product(UUID id, String sku, String name, String price, int stock) {
        Product p = new Product(sku, name, new BigDecimal(price), stock);
        ReflectionTestUtils.setField(p, "id", id);
        ReflectionTestUtils.setField(p, "createdAt", Instant.parse("2026-12-03T10:00:00Z"));
        return p;
    }

    public static Product mouse(int stock) {
        return product(MOUSE_ID, "MOUSE-001", "Wireless Mouse", "29.99", stock);
    }

    public static Product keyboard(int stock) {
        return product(KEYBOARD_ID, "KEYB-001", "Mechanical Keyboard", "89.50", stock);
    }

    /** An order as if it had been persisted, with the given items. */
    public static Order order(UUID id, Customer customer, OrderItem... items) {
        Order o = new Order(customer);
        for (OrderItem item : items) {
            o.addItem(item);
        }
        ReflectionTestUtils.setField(o, "id", id);
        Instant now = Instant.parse("2026-12-03T10:00:00Z");
        ReflectionTestUtils.setField(o, "createdAt", now);
        ReflectionTestUtils.setField(o, "updatedAt", now);
        return o;
    }

    public static void assignId(Object entity, UUID id) {
        ReflectionTestUtils.setField(entity, "id", id);
    }
}
