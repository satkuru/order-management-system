package com.oms.events;

import com.oms.order.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Event payload published to the {@code order-events} Kafka topic (key = orderId).
 * Also used as the in-process Spring application event that triggers publication after commit.
 */
public record OrderEvent(
        UUID eventId,
        OrderEventType eventType,
        UUID orderId,
        UUID customerId,
        OrderStatus status,
        BigDecimal totalAmount,
        Instant occurredAt) {

    public static OrderEvent of(OrderEventType type, UUID orderId, UUID customerId,
                                OrderStatus status, BigDecimal totalAmount) {
        return new OrderEvent(UUID.randomUUID(), type, orderId, customerId, status, totalAmount, Instant.now());
    }
}
